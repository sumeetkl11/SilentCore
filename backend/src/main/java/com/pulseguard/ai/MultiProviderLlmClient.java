package com.pulseguard.ai;

import com.pulseguard.ai.GeminiClientAdapter.AssistantReplyResult;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Routes non-Gemini BYOK LLM keys (OpenAI, Anthropic, Groq, OpenRouter) to their native chat APIs
 * with strict connect/read timeouts so assistant requests never hang indefinitely.
 */
final class MultiProviderLlmClient {

    enum Provider { GEMINI, OPENAI, ANTHROPIC, GROQ, OPENROUTER }

    private static final RestClient HTTP = buildClient();

    private MultiProviderLlmClient() {
    }

    static Provider detectProvider(String apiKey) {
        if (apiKey == null) return Provider.GEMINI;
        String k = apiKey.trim();
        if (k.startsWith("sk-ant-")) return Provider.ANTHROPIC;
        if (k.startsWith("gsk_")) return Provider.GROQ;
        if (k.startsWith("sk-or-")) return Provider.OPENROUTER;
        if (k.startsWith("sk-")) return Provider.OPENAI;
        return Provider.GEMINI;
    }

    static AssistantReplyResult call(Provider provider, String apiKey, String systemPrompt, String userContent) {
        return switch (provider) {
            case ANTHROPIC -> callAnthropic(apiKey, systemPrompt, userContent);
            case GROQ -> callOpenAiCompatible("https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile", apiKey, systemPrompt, userContent);
            case OPENROUTER -> callOpenAiCompatible("https://openrouter.ai/api/v1/chat/completions", "openai/gpt-4o-mini", apiKey, systemPrompt, userContent);
            case OPENAI -> callOpenAiCompatible("https://api.openai.com/v1/chat/completions", "gpt-4o-mini", apiKey, systemPrompt, userContent);
            case GEMINI -> throw new IllegalArgumentException("GEMINI must be handled by GeminiClientAdapter");
        };
    }

    private static AssistantReplyResult callOpenAiCompatible(
            String endpoint, String model, String apiKey, String systemPrompt, String userContent) {
        JsonNode root = HTTP.post()
                .uri(endpoint)
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "model", model,
                        "max_tokens", 1024,
                        "temperature", 0.2,
                        "messages", List.of(
                                Map.of("role", "system", "content", systemPrompt),
                                Map.of("role", "user", "content", userContent))))
                .retrieve()
                .body(JsonNode.class);
        if (root == null) throw new PulseGuardException(ErrorCode.AI_DISABLED, "Empty LLM response");
        String text = root.path("choices").path(0).path("message").path("content").asString("");
        if (text.isBlank()) throw new PulseGuardException(ErrorCode.AI_DISABLED, "LLM returned an empty reply");
        int inTok = root.path("usage").path("prompt_tokens").asInt(0);
        int outTok = root.path("usage").path("completion_tokens").asInt(0);
        return new AssistantReplyResult(text.trim(), inTok, outTok, root.path("model").asString(model));
    }

    private static AssistantReplyResult callAnthropic(String apiKey, String systemPrompt, String userContent) {
        String model = "claude-sonnet-4-20250514";
        JsonNode root = HTTP.post()
                .uri("https://api.anthropic.com/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "model", model,
                        "max_tokens", 1024,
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

    private static RestClient buildClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(factory).build();
    }
}
