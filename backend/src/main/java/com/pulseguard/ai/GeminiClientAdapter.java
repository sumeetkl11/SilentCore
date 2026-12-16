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
    private final String groqApiKey;
    private final String groqModel;
    private final String model;
    private final String embeddingModel;
    private final int embeddingDimensions;
    private final JsonMapper jsonMapper;

    public GeminiClientAdapter(
            String apiKey, String model, String embeddingModel, int embeddingDimensions, JsonMapper jsonMapper) {
        this("", "llama-3.1-8b-instant", apiKey, model, embeddingModel, embeddingDimensions, jsonMapper);
    }

    @Autowired
    public GeminiClientAdapter(
            @Value("${pulseguard.ai.groq-api-key:}") String groqApiKey,
            @Value("${pulseguard.ai.groq-model:llama-3.1-8b-instant}") String groqModel,
            @Value("${pulseguard.ai.api-key:}") String apiKey,
            @Value("${pulseguard.ai.model:gemini-2.5-flash}") String model,
            @Value("${pulseguard.ai.embedding-model:gemini-embedding-001}") String embeddingModel,
            @Value("${pulseguard.ai.embedding-dimensions:768}") int embeddingDimensions,
            JsonMapper jsonMapper) {
        this.groqApiKey = groqApiKey == null ? "" : groqApiKey.trim();
        this.groqModel = (groqModel == null || groqModel.isBlank()) ? "llama-3.1-8b-instant" : groqModel.trim();
        this.model = (model == null || model.isBlank()) ? "gemini-2.5-flash" : model.trim();
        this.embeddingModel = embeddingModel;
        this.embeddingDimensions = embeddingDimensions;
        this.jsonMapper = jsonMapper;
        this.client = (apiKey != null && !apiKey.isBlank())
                ? Client.builder().apiKey(apiKey.trim()).httpOptions(TIMEOUT_OPTIONS).build()
                : null;
    }

    public boolean isEnabled() { return !groqApiKey.isBlank() || client != null; }
    public String explainModel() { return !groqApiKey.isBlank() ? groqModel : model; }
    public String embeddingModel() { return embeddingModel; }

    public GenerationResult generateDriftExplanation(String prompt) {
        if (!isEnabled()) {
            throw new PulseGuardException(ErrorCode.AI_DISABLED, "AI analysis is disabled because no server LLM API key is configured");
        }
        if (!groqApiKey.isBlank()) {
            AssistantReplyResult groq = MultiProviderLlmClient.call(
                    Provider.GROQ, groqApiKey, groqModel,
                    "You are SilentCore's SRE drift analyst. Respond strictly with valid JSON matching the requested fields.",
                    prompt, true);
            AiExplanationDto parsed = jsonMapper.readValue(groq.answer(), AiExplanationDto.class);
            return new GenerationResult(parsed, groq.promptTokens(), groq.completionTokens(), groq.modelName());
        }
        try {
            GenerateContentConfig config = GenerateContentConfig.builder()
                    .responseMimeType("application/json").responseSchema(EXPLANATION_SCHEMA).temperature(0.2f).build();
            GenerateContentResponse response = client.models.generateContent(model, prompt, config);
            AiExplanationDto parsed = jsonMapper.readValue(response.text(), AiExplanationDto.class);
            GenerateContentResponseUsageMetadata usage = response.usageMetadata().orElse(null);
            int inTok = usage != null ? usage.promptTokenCount().orElse(0) : 0;
            int outTok = usage != null ? usage.candidatesTokenCount().orElse(0) : 0;
            return new GenerationResult(parsed, inTok, outTok, model);
        } catch (RuntimeException ex) {
            throw new PulseGuardException(ErrorCode.AI_DISABLED, "AI drift explanation request failed: " + ex.getClass().getSimpleName());
        }
    }

    public AssistantReplyResult generateAssistantReply(String systemPrompt, String userContextJson, String optionalUserApiKey) {
        return generateAssistantReply(systemPrompt, userContextJson, optionalUserApiKey, null, null);
    }

    public AssistantReplyResult generateAssistantReply(
            String systemPrompt, String userContextJson,
            String optionalUserApiKey, String explicitProvider, String modelOverride) {
        boolean usingByok = optionalUserApiKey != null && !optionalUserApiKey.isBlank();
        if (!usingByok && !isEnabled()) {
            throw new PulseGuardException(ErrorCode.AI_DISABLED, "AI assistant is disabled because no LLM API key is configured");
        }
        if (!usingByok && !groqApiKey.isBlank()) {
            return MultiProviderLlmClient.call(Provider.GROQ, groqApiKey, groqModel, systemPrompt, userContextJson, false);
        }
        try {
            if (usingByok) {
                String trimmedKey = optionalUserApiKey.trim();
                Provider provider = MultiProviderLlmClient.resolveProvider(explicitProvider, trimmedKey);
                if (provider != Provider.GEMINI) {
                    return MultiProviderLlmClient.call(provider, trimmedKey, modelOverride, systemPrompt, userContextJson, false);
                }
            }
            String effectiveGeminiModel = (usingByok && modelOverride != null && !modelOverride.isBlank())
                    ? modelOverride.trim() : model;
            GenerateContentConfig config = GenerateContentConfig.builder()
                    .systemInstruction(Content.fromParts(Part.fromText(systemPrompt)))
                    .maxOutputTokens(1024).temperature(0.2f).build();
            GenerateContentResponse response;
            if (usingByok) {
                try (Client byokClient = openByokClient(optionalUserApiKey.trim())) {
                    response = executeGenerateContent(byokClient, effectiveGeminiModel, userContextJson, config);
                }
            } else {
                response = executeGenerateContent(client, effectiveGeminiModel, userContextJson, config);
            }
            String text = response.text();
            if (text == null || text.isBlank()) {
                throw new PulseGuardException(ErrorCode.AI_DISABLED, "AI assistant returned an empty response");
            }
            GenerateContentResponseUsageMetadata usage = response.usageMetadata().orElse(null);
            int inTok = usage != null ? usage.promptTokenCount().orElse(0) : 0;
            int outTok = usage != null ? usage.candidatesTokenCount().orElse(0) : 0;
            return new AssistantReplyResult(text.trim(), inTok, outTok, effectiveGeminiModel);
        } catch (PulseGuardException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("LLM assistant call failed (byok={}): {}", usingByok, ex.getClass().getSimpleName());
            String safeMessage = usingByok
                    ? "LLM request using your saved API key failed; check the key, model ID, or quota in Settings."
                    : "AI assistant request failed or timed out; core monitoring remains unaffected.";
            throw new PulseGuardException(ErrorCode.AI_DISABLED, safeMessage);
        }
    }

    Client openByokClient(String trimmedApiKey) {
        return Client.builder().apiKey(trimmedApiKey).httpOptions(TIMEOUT_OPTIONS).build();
    }

    GenerateContentResponse executeGenerateContent(Client target, String prompt, GenerateContentConfig config) {
        return target.models.generateContent(model, prompt, config);
    }

    GenerateContentResponse executeGenerateContent(Client target, String targetModel, String prompt, GenerateContentConfig config) {
        return model.equals(targetModel)
                ? executeGenerateContent(target, prompt, config)
                : target.models.generateContent(targetModel, prompt, config);
    }

    public Optional<EmbeddingResult> embedText(String text) {
        if (client == null || text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            EmbedContentConfig config = EmbedContentConfig.builder().outputDimensionality(embeddingDimensions).build();
            EmbedContentResponse response = client.models.embedContent(embeddingModel, text, config);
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
