package com.pulseguard.ai;

import com.pulseguard.ai.GeminiClientAdapter.AssistantReplyResult;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

/** Routes LLM calls across providers with dynamic model resolution, 404 self-heal, SSE streaming. */
final class MultiProviderLlmClient {

    private static final Logger log = LoggerFactory.getLogger(MultiProviderLlmClient.class);
    private static final int ASSISTANT_MAX_TOKENS = 1400;
    private static final RestClient HTTP = buildClient();

    enum Provider { GEMINI, GROQ, NVIDIA, OPENAI, ANTHROPIC, OPENROUTER }

    private MultiProviderLlmClient() { }

    static Provider detectProvider(String apiKey) {
        if (apiKey == null) return Provider.GEMINI;
        String k = apiKey.trim();
        if (k.startsWith("sk-ant-")) return Provider.ANTHROPIC;
        if (k.startsWith("gsk_")) return Provider.GROQ;
        if (k.startsWith("nvapi-")) return Provider.NVIDIA;
        if (k.startsWith("sk-or-")) return Provider.OPENROUTER;
        if (k.startsWith("AIza")) return Provider.GEMINI;
        if (k.startsWith("sk-")) return Provider.OPENAI;
        return Provider.GEMINI;
    }

    static Provider resolveProvider(String explicitProvider, String apiKey) {
        if (explicitProvider != null && !explicitProvider.isBlank()
                && !"AUTO".equalsIgnoreCase(explicitProvider.trim())) {
            try {
                return Provider.valueOf(explicitProvider.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Unsupported LLM provider: " + explicitProvider);
            }
        }
        return detectProvider(apiKey);
    }

    static String defaultFastModel(Provider provider) {
        return switch (provider) {
            case GROQ -> "openai/gpt-oss-20b";
            case NVIDIA -> "meta/llama-3.1-8b-instruct";
            case OPENAI -> "gpt-4o-mini";
            case ANTHROPIC -> "claude-haiku-4-5-20251001";
            case OPENROUTER -> "openai/gpt-4o-mini";
            case GEMINI -> "gemini-2.5-flash";
        };
    }

    static AssistantReplyResult call(Provider provider, String apiKey, String modelOverride,
            String systemPrompt, String userContent, boolean jsonObjectMode) {
        String model = effectiveModel(provider, apiKey, modelOverride);
        try {
            return invoke(provider, apiKey, model, systemPrompt, userContent, jsonObjectMode);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 404 && apiKey != null && !apiKey.isBlank()) {
                // 404 self-heal: evict stale cache, re-resolve from the live catalog, retry once.
                LlmModelCatalogService.invalidateResolution(provider);
                String healed = effectiveModel(provider, apiKey, null);
                if (!healed.equalsIgnoreCase(model)) {
                    log.warn("{} model {} gone (HTTP 404); retrying with live model {}", provider, model, healed);
                    return invoke(provider, apiKey, healed, systemPrompt, userContent, jsonObjectMode);
                }
            }
            throw mapHttpFailure(provider, model, status);
        } catch (PulseGuardException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("{} request failed ({})", provider, ex.getClass().getSimpleName());
            throw new PulseGuardException(ErrorCode.AI_DISABLED,
                    provider + " connection failed or timed out; core monitoring remains unaffected.");
        }
    }

    private static String effectiveModel(Provider provider, String apiKey, String override) {
        if (override != null && !override.isBlank()) return override.trim();
        String resolved = LlmModelCatalogService.resolveChatModel(provider, apiKey);
        return resolved == null || resolved.isBlank() ? defaultFastModel(provider) : resolved;
    }

    private static AssistantReplyResult invoke(Provider provider, String apiKey, String model,
            String systemPrompt, String userContent, boolean jsonObjectMode) {
        return switch (provider) {
            case ANTHROPIC -> callAnthropic(apiKey, model, systemPrompt, userContent);
            case GROQ, NVIDIA, OPENROUTER, OPENAI ->
                    callOpenAiCompatible(provider, model, apiKey, systemPrompt, userContent, jsonObjectMode);
            case GEMINI -> throw new IllegalArgumentException("GEMINI must be handled by GeminiClientAdapter");
        };
    }

    static PulseGuardException mapHttpFailure(Provider provider, String model, int status) {
        log.warn("{} request rejected for model {} with HTTP {}", provider, model, status);
        String msg = switch (status) {
            case 401, 403 -> provider + " rejected the API key (HTTP " + status + "). Check or rotate your key in Settings.";
            case 404 -> provider + " could not find model \"" + model + "\" (HTTP 404). Pick a valid model in Settings.";
            case 429 -> provider + " rate limit or quota exceeded (HTTP 429). Switch to a lighter model or retry shortly.";
            default -> provider + " returned HTTP " + status + "; core monitoring remains unaffected.";
        };
        return new PulseGuardException(ErrorCode.AI_DISABLED, msg);
    }

    private static AssistantReplyResult callOpenAiCompatible(
            Provider provider, String model, String apiKey,
            String systemPrompt, String userContent, boolean jsonObjectMode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", ASSISTANT_MAX_TOKENS);
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userContent)));
        if (jsonObjectMode) body.put("response_format", Map.of("type", "json_object"));
        JsonNode root = HTTP.post()
                .uri(chatEndpoint(provider))
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (root == null) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Empty LLM response");
        String text = root.path("choices").path(0).path("message").path("content").asString("");
        if (text.isBlank()) throw new PulseGuardException(ErrorCode.AI_DISABLED, "LLM returned an empty reply");
        String finish = root.path("choices").path(0).path("finish_reason").asString("");
        return new AssistantReplyResult(text.trim(),
                root.path("usage").path("prompt_tokens").asInt(0),
                root.path("usage").path("completion_tokens").asInt(0),
                root.path("model").asString(model),
                "length".equalsIgnoreCase(finish));
    }

    private static AssistantReplyResult callAnthropic(String apiKey, String model,
            String systemPrompt, String userContent) {
        JsonNode root = HTTP.post()
                .uri(chatEndpoint(Provider.ANTHROPIC))
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("model", model, "max_tokens", ASSISTANT_MAX_TOKENS,
                        "system", systemPrompt, "messages", List.of(Map.of("role", "user", "content", userContent))))
                .retrieve()
                .body(JsonNode.class);
        if (root == null) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Empty Anthropic response");
        String text = root.path("content").path(0).path("text").asString("");
        if (text.isBlank()) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Anthropic returned an empty reply");
        String stop = root.path("stop_reason").asString("");
        return new AssistantReplyResult(text.trim(),
                root.path("usage").path("input_tokens").asInt(0),
                root.path("usage").path("output_tokens").asInt(0),
                root.path("model").asString(model),
                "max_tokens".equalsIgnoreCase(stop));
    }

    /** Streams an OpenAI-compatible SSE completion (60s timeout); onDelta fires per content chunk. */
    static AssistantReplyResult streamChat(Provider provider, String apiKey, String model,
            String systemPrompt, String userContent, Consumer<String> onDelta) {
        try {
            JsonMapper mapper = JsonMapper.builder().build();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("max_tokens", ASSISTANT_MAX_TOKENS);
            body.put("temperature", 0.2);
            body.put("stream", true);
            body.put("stream_options", Map.of("include_usage", true));
            body.put("messages", List.of(
                    Map.of("role", "system", "content", systemPrompt),
                    Map.of("role", "user", "content", userContent)));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(chatEndpoint(provider)))
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<InputStream> resp = HttpClient.newHttpClient()
                    .send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (resp.statusCode() != 200) throw mapHttpFailure(provider, model, resp.statusCode());
            StringBuilder full = new StringBuilder();
            int inTok = 0, outTok = 0;
            String served = model;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) continue;
                    String payload = line.substring(5).trim();
                    if ("[DONE]".equals(payload)) break;
                    JsonNode chunk = mapper.readTree(payload);
                    String delta = chunk.path("choices").path(0).path("delta").path("content").asString("");
                    if (!delta.isEmpty()) {
                        full.append(delta);
                        onDelta.accept(delta);
                    }
                    inTok = chunk.path("usage").path("prompt_tokens").asInt(inTok);
                    outTok = chunk.path("usage").path("completion_tokens").asInt(outTok);
                    String m = chunk.path("model").asString("");
                    if (!m.isBlank()) served = m;
                }
            }
            if (full.isEmpty()) throw new PulseGuardException(ErrorCode.AI_DISABLED, "LLM returned an empty reply");
            return new AssistantReplyResult(full.toString(), inTok, outTok, served);
        } catch (PulseGuardException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new PulseGuardException(ErrorCode.AI_DISABLED,
                    provider + " stream interrupted or timed out; core monitoring remains unaffected.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PulseGuardException(ErrorCode.AI_DISABLED, provider + " streaming interrupted.");
        }
    }

    private static String chatEndpoint(Provider provider) {
        return switch (provider) {
            case GROQ -> "https://api.groq.com/openai/v1/chat/completions";
            case NVIDIA -> "https://integrate.api.nvidia.com/v1/chat/completions";
            case OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions";
            case OPENAI -> "https://api.openai.com/v1/chat/completions";
            case ANTHROPIC -> "https://api.anthropic.com/v1/messages";
            case GEMINI -> throw new IllegalArgumentException("GEMINI uses Google GenAI SDK");
        };
    }

    static RestClient buildClient() {
        HttpClient jdkClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdkClient);
        factory.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(factory).build();
    }
}
