package com.pulseguard.ai;

import com.google.genai.Client;
import com.google.genai.types.Content;
import com.google.genai.types.EmbedContentConfig;
import com.google.genai.types.EmbedContentResponse;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.GenerateContentResponseUsageMetadata;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.Part;
import com.google.genai.types.Schema;
import com.google.genai.types.Type;
import com.google.genai.types.UsageMetadata;
import com.pulseguard.ai.AiDtos.AiExplanationDto;
import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class GeminiClientAdapter {

    private static final Logger log = LoggerFactory.getLogger(GeminiClientAdapter.class);
    private static final int AI_HTTP_TIMEOUT_MS = 20_000;
    private static final HttpOptions TIMEOUT_OPTIONS = HttpOptions.builder().timeout(AI_HTTP_TIMEOUT_MS).build();

    public record GenerationResult(AiExplanationDto explanation, int promptTokens, int completionTokens, String modelName) {}
    public record EmbeddingResult(float[] vector, int promptTokens, String modelName) {}
    public record AssistantReplyResult(String answer, int promptTokens, int completionTokens, String modelName) {}

    private static final Schema EXPLANATION_SCHEMA = Schema.builder()
            .type(Type.Known.OBJECT)
            .properties(Map.of(
                    "summary", Schema.builder().type(Type.Known.STRING).build(),
                    "probableImpact", Schema.builder().type(Type.Known.STRING).build(),
                    "recommendedChecks", Schema.builder().type(Type.Known.ARRAY).items(Schema.builder().type(Type.Known.STRING).build()).build(),
                    "evidenceCitations", Schema.builder().type(Type.Known.ARRAY).items(Schema.builder().type(Type.Known.STRING).build()).build()))
            .required(List.of("summary", "probableImpact", "recommendedChecks", "evidenceCitations"))
            .build();

    private final Client client;
    private final ServerLlmFallbackChain serverChain;
    private final String model;
    private final String embeddingModel;
    private final int embeddingDimensions;
    private final JsonMapper jsonMapper;

    public GeminiClientAdapter(
            String apiKey, String model, String embeddingModel, int embeddingDimensions, JsonMapper jsonMapper) {
        this("", "", "", "meta/llama-3.1-8b-instruct", "", "openai/gpt-4o-mini",
                apiKey, model, "", embeddingModel, embeddingDimensions, jsonMapper);
    }

    @Autowired
    public GeminiClientAdapter(
            @Value("${pulseguard.ai.groq-api-key:}") String groqApiKey,
            @Value("${pulseguard.ai.groq-model:openai/gpt-oss-20b}") String groqModel,
            @Value("${pulseguard.ai.nvidia-api-key:}") String nvidiaApiKey,
            @Value("${pulseguard.ai.nvidia-model:meta/llama-3.1-8b-instruct}") String nvidiaModel,
            @Value("${pulseguard.ai.openrouter-api-key:}") String openRouterApiKey,
            @Value("${pulseguard.ai.openrouter-model:openai/gpt-4o-mini}") String openRouterModel,
            @Value("${pulseguard.ai.api-key:}") String apiKey,
            @Value("${pulseguard.ai.model:gemini-2.5-flash}") String model,
            @Value("${pulseguard.ai.fallback-keys:}") String extraFallbackKeys,
            @Value("${pulseguard.ai.embedding-model:gemini-embedding-001}") String embeddingModel,
            @Value("${pulseguard.ai.embedding-dimensions:768}") int embeddingDimensions,
            JsonMapper jsonMapper) {
        this.model = (model == null || model.isBlank()) ? "gemini-2.5-flash" : model.trim();
        this.embeddingModel = embeddingModel;
        this.embeddingDimensions = embeddingDimensions;
        this.jsonMapper = jsonMapper;
        this.serverChain = ServerLlmFallbackChain.fromKeys(
                groqApiKey, groqModel, nvidiaApiKey, nvidiaModel, openRouterApiKey, openRouterModel,
                apiKey, this.model, extraFallbackKeys);
        String geminiServerKey = serverChain.firstKeyFor(Provider.GEMINI);
        this.client = !geminiServerKey.isBlank()
                ? Client.builder().apiKey(geminiServerKey).httpOptions(TIMEOUT_OPTIONS).build()
                : null;
    }

    public boolean isEnabled() { return !serverChain.isEmpty(); }
    public String explainModel() { return serverChain.primaryModelOr(model); }
    public String embeddingModel() { return embeddingModel; }

    public GenerationResult generateDriftExplanation(String prompt) {
        return generateDriftExplanation(prompt, null, null, null);
    }

    public GenerationResult generateDriftExplanation(
            String prompt, String optionalUserApiKey, String explicitProvider, String modelOverride) {
        if (optionalUserApiKey != null && !optionalUserApiKey.isBlank()) {
            String trimmed = optionalUserApiKey.trim();
            Provider provider = MultiProviderLlmClient.resolveProvider(explicitProvider, trimmed);
            if (provider == Provider.GEMINI) {
                try (Client byok = openByokClient(trimmed)) {
                    String m = (modelOverride != null && !modelOverride.isBlank()) ? modelOverride.trim() : model;
                    return invokeGeminiDrift(byok, m, prompt);
                }
            }
            AssistantReplyResult res = MultiProviderLlmClient.call(
                    provider, trimmed, modelOverride,
                    "You are SilentCore's SRE drift analyst. Respond strictly with valid JSON matching the requested fields.",
                    prompt, provider == Provider.GROQ || provider == Provider.OPENAI);
            AiExplanationDto parsed = jsonMapper.readValue(stripJsonFences(res.answer()), AiExplanationDto.class);
            return new GenerationResult(parsed, res.promptTokens(), res.completionTokens(), res.modelName());
        }
        if (!isEnabled()) {
            throw new PulseGuardException(ErrorCode.AI_DISABLED, "AI analysis is disabled because no server LLM API key is configured");
        }
        AssistantReplyResult reply = serverChain.executeWithFallback(c -> {
            if (c.provider() == Provider.GEMINI) {
                GenerationResult gem = invokeGeminiDrift(resolveServerGeminiClient(c.apiKey()), c.model(), prompt);
                return new AssistantReplyResult(jsonMapper.writeValueAsString(gem.explanation()), gem.promptTokens(), gem.completionTokens(), gem.modelName());
            }
            return MultiProviderLlmClient.call(
                    c.provider(), c.apiKey(), c.model(),
                    "You are SilentCore's SRE drift analyst. Respond strictly with valid JSON matching the requested fields.",
                    prompt, c.provider() == Provider.GROQ || c.provider() == Provider.OPENAI);
        }, Instant.now());
        AiExplanationDto parsed = jsonMapper.readValue(stripJsonFences(reply.answer()), AiExplanationDto.class);
        return new GenerationResult(parsed, reply.promptTokens(), reply.completionTokens(), reply.modelName());
    }

    public AssistantReplyResult generateAssistantReply(String systemPrompt, String userContextJson, String optionalUserApiKey) {
        return generateAssistantReply(systemPrompt, userContextJson, optionalUserApiKey, null, null);
    }

    public AssistantReplyResult generateAssistantReply(
            String systemPrompt, String userContextJson,
            String optionalUserApiKey, String explicitProvider, String modelOverride) {
        boolean usingByok = optionalUserApiKey != null && !optionalUserApiKey.isBlank();
        if (!usingByok) {
            return serverChain.executeWithFallback(c -> c.provider() == Provider.GEMINI
                    ? invokeGeminiAssistant(resolveServerGeminiClient(c.apiKey()), c.model(), systemPrompt, userContextJson, false)
                    : MultiProviderLlmClient.call(c.provider(), c.apiKey(), c.model(), systemPrompt, userContextJson, false),
                    Instant.now());
        }
        String trimmedKey = optionalUserApiKey.trim();
        Provider provider = MultiProviderLlmClient.resolveProvider(explicitProvider, trimmedKey);
        if (provider != Provider.GEMINI) {
            return MultiProviderLlmClient.call(provider, trimmedKey, modelOverride, systemPrompt, userContextJson, false);
        }
        String effectiveGeminiModel = (modelOverride != null && !modelOverride.isBlank()) ? modelOverride.trim() : model;
        try (Client byokClient = openByokClient(trimmedKey)) {
            return invokeGeminiAssistant(byokClient, effectiveGeminiModel, systemPrompt, userContextJson, true);
        }
    }

    public AssistantReplyResult streamAssistantReply(String sys, String ctx, Consumer<String> onDelta) {
        return serverChain.executeWithFallback(c -> c.provider() == Provider.GEMINI
                ? emitGeminiAsOneDelta(resolveServerGeminiClient(c.apiKey()), c.model(), sys, ctx, onDelta)
                : MultiProviderLlmClient.streamChat(c.provider(), c.apiKey(), c.model(), sys, ctx, onDelta),
                Instant.now());
    }

    private AssistantReplyResult emitGeminiAsOneDelta(
            Client target, String targetModel, String sys, String ctx, Consumer<String> onDelta) {
        AssistantReplyResult full = invokeGeminiAssistant(target, targetModel, sys, ctx, false);
        onDelta.accept(full.answer());
        return full;
    }

    private GenerationResult invokeGeminiDrift(Client target, String targetModel, String prompt) {
        try {
            GenerateContentConfig config = GenerateContentConfig.builder()
                    .responseMimeType("application/json").responseSchema(EXPLANATION_SCHEMA).temperature(0.2f).build();
            GenerateContentResponse response = target.models.generateContent(targetModel, prompt, config);
            AiExplanationDto parsed = jsonMapper.readValue(response.text(), AiExplanationDto.class);
            GenerateContentResponseUsageMetadata usage = response.usageMetadata().orElse(null);
            int inTok = usage != null ? usage.promptTokenCount().orElse(0) : 0;
            int outTok = usage != null ? usage.candidatesTokenCount().orElse(0) : 0;
            return new GenerationResult(parsed, inTok, outTok, targetModel);
        } catch (RuntimeException ex) {
            throw new PulseGuardException(ErrorCode.AI_DISABLED, "Gemini drift explanation failed: " + ex.getClass().getSimpleName());
        }
    }

    private AssistantReplyResult invokeGeminiAssistant(
            Client target, String targetModel, String systemPrompt, String userContextJson, boolean usingByok) {
        try {
            GenerateContentConfig config = GenerateContentConfig.builder()
                    .systemInstruction(Content.fromParts(Part.fromText(systemPrompt)))
                    .maxOutputTokens(1024).temperature(0.2f).build();
            GenerateContentResponse response = executeGenerateContent(target, targetModel, userContextJson, config);
            String text = response.text();
            if (text == null || text.isBlank()) {
                throw new PulseGuardException(ErrorCode.AI_DISABLED, "AI assistant returned an empty response");
            }
            GenerateContentResponseUsageMetadata usage = response.usageMetadata().orElse(null);
            int inTok = usage != null ? usage.promptTokenCount().orElse(0) : 0;
            int outTok = usage != null ? usage.candidatesTokenCount().orElse(0) : 0;
            return new AssistantReplyResult(text.trim(), inTok, outTok, targetModel);
        } catch (PulseGuardException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Gemini assistant call failed (byok={}): {}", usingByok, ex.getClass().getSimpleName());
            String safeMessage = usingByok
                    ? "LLM request using your saved API key failed; check the key, model ID, or quota in Settings."
                    : "Gemini assistant request failed or timed out; falling back if another provider is available.";
            throw new PulseGuardException(ErrorCode.AI_DISABLED, safeMessage);
        }
    }

    private Client resolveServerGeminiClient(String fallbackApiKey) {
        return client != null ? client : openByokClient(fallbackApiKey);
    }

    private static String stripJsonFences(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.startsWith("```")) {
            int firstNl = t.indexOf('\n');
            if (firstNl > 0) t = t.substring(firstNl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    Client openByokClient(String trimmedApiKey) { return Client.builder().apiKey(trimmedApiKey).httpOptions(TIMEOUT_OPTIONS).build(); }
    GenerateContentResponse executeGenerateContent(Client target, String prompt, GenerateContentConfig config) { return target.models.generateContent(model, prompt, config); }
    GenerateContentResponse executeGenerateContent(Client target, String targetModel, String prompt, GenerateContentConfig config) {
        return model.equals(targetModel) ? executeGenerateContent(target, prompt, config) : target.models.generateContent(targetModel, prompt, config);
    }

    public Optional<EmbeddingResult> embedText(String text) {
        if (client == null || text == null || text.isBlank()) return Optional.empty();
        try {
            EmbedContentResponse response = client.models.embedContent(
                    embeddingModel, text, EmbedContentConfig.builder().outputDimensionality(embeddingDimensions).build());
            List<Float> values = response.embeddings().filter(l -> !l.isEmpty()).flatMap(l -> l.get(0).values()).orElse(List.of());
            if (values.size() != embeddingDimensions) return Optional.empty();
            float[] vector = new float[embeddingDimensions];
            for (int i = 0; i < embeddingDimensions; i++) vector[i] = values.get(i);
            int promptTokens = response.usageMetadata().flatMap(UsageMetadata::promptTokenCount).orElse(0);
            return Optional.of(new EmbeddingResult(vector, promptTokens, embeddingModel));
        } catch (RuntimeException ex) {
            log.warn("Gemini embedding failed gracefully: {}", ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @PreDestroy
    void close() { if (client != null) client.close(); }
}