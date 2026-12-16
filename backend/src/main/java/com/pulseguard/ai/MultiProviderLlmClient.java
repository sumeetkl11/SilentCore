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

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Routes LLM calls across Groq, NVIDIA NIM, OpenAI, Anthropic, and OpenRouter
 * using JdkClientHttpRequestFactory and compact token budgets.
 */
final class MultiProviderLlmClient {

    private static final Logger log = LoggerFactory.getLogger(MultiProviderLlmClient.class);
    private static final int ASSISTANT_MAX_TOKENS = 768;
    private static final RestClient HTTP = buildClient();

    enum Provider { GEMINI, GROQ, NVIDIA, OPENAI, ANTHROPIC, OPENROUTER }

    private MultiProviderLlmClient() {
    }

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

    /**
     * Resolve a chat-able model dynamically from the provider's live /models catalog.
     * Cached 1h TTL per provider. Returns "" if discovery fails or no valid model found.
     * Caller should fall back to defaultFastModel(provider) when result is blank.
     */
    static String resolveChatModel(Provider provider, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) return "";
        // Lazy init cache
        var cache = holder.computeIfAbsent(provider, p -> new ConcurrentHashMap<String, Instant>());
        var entry = cache.get(apiKey.hashCode() % 1000); // simplified shard key
        if (entry != null && !Instant.now().isAfter(entry.expiresAt())) {
            return entry.modelId;
        }
        try {
            LlmModelCatalogService catalog = new LlmModelCatalogService();
            ModelCatalogResponse resp = catalog.discoverModels(apiKey, provider.name());
            List<String> chatModels = resp.models().stream()
                    .filter(m -> !m.id().isBlank())
                    .map(DiscoveredModelDto::id)
                    .toList();
            if (chatModels.isEmpty()) return "";
            // pick first (already ranked lightweight-first)
            String chosen = chatModels.get(0);
            // update cache
            cache.computeIfAbsent(apiKey.hashCode() % 1000, k -> new CacheEntry()).expiresAt = Instant.now().plusSeconds(3600);
            cache.get(apiKey.hashCode() % 1000).modelId = chosen;
            return chosen;
        } catch (Exception ex) {
            log.warn("Dynamic model resolution failed for {}: {}", provider, ex.toString());
            return "";
        }
    }

    // holder for per-provider per-key cache (simplified — 1h TTL, sharded by hash)
    private static final Map<Provider, Map<Integer, CacheEntry>> holder = new ConcurrentHashMap<>();
    private static class CacheEntry { Instant expiresAt; String modelId; }

    static String chatEndpoint(Provider provider) {
        return switch (provider) {
            case GROQ -> "https://api.groq.com/openai/v1/chat/completions";
            case NVIDIA -> "https://integrate.api.nvidia.com/v1/chat/completions";
            case OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions";
            case OPENAI -> "https://api.openai.com/v1/chat/completions";
            case ANTHROPIC -> "https://api.anthropic.com/v1/messages";
            case GEMINI -> throw new IllegalArgumentException("GEMINI uses Google GenAI SDK");
        };
    }

    static AssistantReplyResult call(Provider provider, String apiKey, String systemPrompt, String userContent) {
        return call(provider, apiKey, null, systemPrompt, userContent, false);
    }

    static AssistantReplyResult call(
            Provider provider, String apiKey, String modelOverride,
            String systemPrompt, String userContent, boolean jsonObjectMode) {
        String effectiveModel = (modelOverride != null && !modelOverride.isBlank())
                ? modelOverride.trim()
                : LlmModelCatalogService.resolveChatModel(provider, apiKey);
        if (effectiveModel == null || effectiveModel.isBlank()) {
            effectiveModel = defaultFastModel(provider);
        }
        try {
            return switch (provider) {
                case ANTHROPIC -> callAnthropic(apiKey, effectiveModel, systemPrompt, userContent);
                case GROQ, NVIDIA, OPENROUTER, OPENAI -> callOpenAiCompatible(
                        chatEndpoint(provider), effectiveModel, apiKey, systemPrompt, userContent, jsonObjectMode);
                case GEMINI -> throw new IllegalArgumentException("GEMINI must be handled by GeminiClientAdapter");
            };
        } catch (PulseGuardException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            // 404 self-heal: if model not found, try live catalog resolution + one retry
            if (status == 404 && apiKey != null && !apiKey.isBlank()) {
                String healed = LlmModelCatalogService.resolveChatModel(provider, apiKey);
                if (healed != null && !healed.isBlank() && !healed.equalsIgnoreCase(effectiveModel)) {
                    log.warn("{} model {} returned 404; auto-retrying with live recommended model {}", provider, effectiveModel, healed);
                    effectiveModel = healed;
                    return switch (provider) {
                        case ANTHROPIC -> callAnthropic(apiKey, effectiveModel, systemPrompt, userContent);
                        case GROQ, NVIDIA, OPENROUTER, OPENAI -> callOpenAiCompatible(
                                chatEndpoint(provider), effectiveModel, apiKey, systemPrompt, userContent, jsonObjectMode);
                        case GEMINI -> throw new IllegalArgumentException("GEMINI must be handled by GeminiClientAdapter");
                    };
                }
            }
            throw mapHttpFailure(provider, effectiveModel, status);
        } catch (RuntimeException ex) {
            log.warn("{} request failed ({}): {}", provider, effectiveModel, ex.getClass().getSimpleName());
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    provider + " connection failed or timed out; core monitoring remains unaffected.");
        }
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
            String endpoint, String model, String apiKey,
            String systemPrompt, String userContent, boolean jsonObjectMode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", ASSISTANT_MAX_TOKENS);
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userContent)));
        if (jsonObjectMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        JsonNode root = HTTP.post()
                .uri(endpoint)
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (root == null) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Empty LLM response");
        String text = root.path("choices").path(0).path("message").path("content").asString("");
        if (text.isBlank()) throw new PulseGuardException(ErrorCode.AI_DISABLED, "LLM returned an empty reply");
        int inTok = root.path("usage").path("prompt_tokens").asInt(0);
        int outTok = root.path("usage").path("completion_tokens").asInt(0);
        return new AssistantReplyResult(text.trim(), inTok, outTok, root.path("model").asString(model));
    }

    private static AssistantReplyResult callAnthropic(
            String apiKey, String model, String systemPrompt, String userContent) {
        JsonNode root = HTTP.post()
                .uri(chatEndpoint(Provider.ANTHROPIC))
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "model", model,
                        "max_tokens", ASSISTANT_MAX_TOKENS,
                        "system", systemPrompt,
                        "messages", List.of(Map.of("role", "user", "content", userContent))))
                .retrieve()
                .body(JsonNode.class);
        if (root == null) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Empty Anthropic response");
        String text = root.path("content").path(0).path("text").asString("");
        if (text.isBlank()) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Anthropic returned an empty reply");
        int inTok = root.path("usage").path("input_tokens").asInt(0);
        int outTok = root.path("usage").path("output_tokens").asInt(0);
        return new AssistantReplyResult(text.trim(), inTok, outTok, root.path("model").asString(model));
    }

    static RestClient buildClient() {
        HttpClient jdkClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(jdkClient);
        factory.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(factory).build();
    }
}
