package com.pulseguard.ai;

import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Discovers live, chat-capable models available to a user's BYOK key (Groq, NVIDIA NIM, OpenAI, Anthropic, OpenRouter, Gemini) and ranks lightweight / low-token models first. */
@Service
public class LlmModelCatalogService {

    private static final Logger log = LoggerFactory.getLogger(LlmModelCatalogService.class);
    private static final int MAX_MODELS_RETURNED = 60;
    private static final List<String> NON_CHAT_MARKERS = List.of(
            "whisper", "tts", "embed", "embedding", "moderation", "dall-e", "image",
            "audio", "realtime", "sora", "babbage", "davinci", "guard", "rerank", "ocr", "translate");

    // Per-provider cache for model resolution (1h TTL, keyed by provider + apiKey hash)
    private static final Map<Provider, Map<Integer, CacheEntry>> resolutionCache = new ConcurrentHashMap<>();

    public record DiscoveredModelDto(String id, boolean lightweight) { }

    public record ModelCatalogResponse(
            String provider,
            String recommendedModel,
            List<DiscoveredModelDto> models
    ) { }

    private final RestClient http;

    public LlmModelCatalogService() {
        this.http = MultiProviderLlmClient.buildClient();
    }

    LlmModelCatalogService(RestClient http) {
        this.http = http;
    }

    /**
     * Dynamically resolves a valid chat model from the provider's live /models endpoint.
     * Returns the top-ranked lightweight model, or "" if discovery fails.
     * Caches result 1 hour per provider+key.
     */
    static String resolveChatModel(Provider provider, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) return "";
        int shard = Math.abs(apiKey.hashCode() % 1000);
        @SuppressWarnings("unchecked")
        Map<Integer, CacheEntry> cacheMap = (Map<Integer, CacheEntry>) resolutionCache.computeIfAbsent(provider, k -> new ConcurrentHashMap<>());
        CacheEntry entry = cacheMap.get(shard);
        if (entry != null && !Instant.now().isAfter(entry.expiresAt)) {
            return entry.modelId;
        }
        try {
            JsonNode root = fetchModelsJson(provider, apiKey);
            List<String> rawIds = extractModelIds(provider, root);
            List<DiscoveredModelDto> sorted = rankChatModels(provider, rawIds);
            String chosen = sorted.isEmpty() ? "" : sorted.get(0).id();
            // update cache
            cacheMap.computeIfAbsent(shard, k -> new CacheEntry()).expiresAt = Instant.now().plusSeconds(3600);
            cacheMap.get(shard).modelId = chosen;
            return chosen;
        } catch (Exception ex) {
            log.warn("Dynamic model resolution failed for {}: {}", provider, ex.toString());
            return "";
        }
    }

    static class CacheEntry { Instant expiresAt; String modelId; }

    public record DiscoveredModelDto(String id, boolean lightweight) { }

    public record ModelCatalogResponse(
            String provider,
            String recommendedModel,
            List<DiscoveredModelDto> models
    ) { }

    public ModelCatalogResponse discoverModels(String apiKey, String explicitProvider) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Provide an API key to load available models");
        }
        String trimmed = apiKey.trim();
        Provider provider = MultiProviderLlmClient.resolveProvider(explicitProvider, trimmed);
        try {
            JsonNode root = fetchModelsJson(provider, trimmed);
            List<String> rawIds = extractModelIds(provider, root);
            List<DiscoveredModelDto> sorted = rankChatModels(provider, rawIds);
            String recommended = sorted.isEmpty()
                    ? MultiProviderLlmClient.defaultFastModel(provider)
                    : sorted.get(0).id();
            return new ModelCatalogResponse(provider.name(), recommended, sorted);
        } catch (PulseGuardException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            log.warn("Model discovery failed for provider {} with status {}", provider, code);
            String msg = (code == 401 || code == 403)
                    ? "API key was rejected by " + provider + " (HTTP " + code + "). Check key permissions."
                    : "Could not load models from " + provider + " (HTTP " + code + ").";
            throw new PulseGuardException(ErrorCode.AI_DISABLED, msg);
        } catch (RuntimeException ex) {
            log.warn("Model discovery failed for provider {}: {}", provider, ex.getClass().getSimpleName());
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    "Could not reach " + provider + " models endpoint; check connection or enter a model ID manually.");
        }
    }

    private JsonNode fetchModelsJson(Provider provider, String apiKey) {
        return switch (provider) {
            case GROQ -> http.get().uri("https://api.groq.com/openai/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case NVIDIA -> http.get().uri("https://integrate.api.nvidia.com/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case OPENAI -> http.get().uri("https://api.openai.com/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case OPENROUTER -> http.get().uri("https://openrouter.ai/api/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case ANTHROPIC -> http.get().uri("https://api.anthropic.com/v1/models")
                    .header("x-api-key", apiKey).header("anthropic-version", "2023-06-01")
                    .retrieve().body(JsonNode.class);
            case GEMINI -> http.get().uri("https://generativelanguage.googleapis.com/v1beta/models")
                    .header("x-goog-api-key", apiKey).retrieve().body(JsonNode.class);
        };
    }

    static List<String> extractModelIds(Provider provider, JsonNode root) {
        if (root == null) return List.of();
        Set<String> ids = new LinkedHashSet<>();
        if (provider == Provider.GEMINI) {
            for (JsonNode m : root.path("models")) {
                boolean canGenerate = false;
                for (JsonNode method : m.path("supportedGenerationMethods")) {
                    if ("generateContent".equals(method.asString(""))) {
                        canGenerate = true;
                        break;
                    }
                }
                if (canGenerate) {
                    String name = m.path("name").asString("");
                    if (name.startsWith("models/")) name = name.substring("models/".length());
                    if (!name.isBlank()) ids.add(name);
                }
            }
            return List.copyOf(ids);
        }
        for (JsonNode item : root.path("data")) {
            String id = item.path("id").asString("");
            if (!id.isBlank()) ids.add(id);
        }
        return List.copyOf(ids);
    }

    static List<DiscoveredModelDto> rankChatModels(Provider provider, List<String> rawIds) {
        List<String> filtered = new ArrayList<>();
        for (String id : rawIds) {
            String lower = id.toLowerCase(Locale.ROOT);
            boolean nonChat = NON_CHAT_MARKERS.stream().anyMatch(lower::contains);
            if (!nonChat) filtered.add(id);
        }
        String preferredDefault = MultiProviderLlmClient.defaultFastModel(provider);
        filtered.sort(Comparator
                .comparingInt((String id) -> scoreModel(id, preferredDefault))
                .thenComparing(Comparator.naturalOrder()));
        return filtered.stream()
                .limit(MAX_MODELS_RETURNED)
                .map(id -> new DiscoveredModelDto(id, isLightweightModel(id)))
                .toList();
    }

    private static int scoreModel(String id, String preferredDefault) {
        if (id.equalsIgnoreCase(preferredDefault)) return 0;
        if (isLightweightModel(id)) return 1;
        return 2;
    }

    static boolean isLightweightModel(String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        return lower.contains("instant") || lower.contains("mini") || lower.contains("flash-lite")
                || lower.contains("flash") || lower.contains("haiku") || lower.contains("8b")
                || lower.contains("7b") || lower.contains("3b") || lower.contains("small")
                || lower.contains("nano") || lower.contains("gpt-oss");
    }
}