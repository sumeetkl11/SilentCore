package com.pulseguard.ai;

import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Discovers live, chat-capable models available to a user's BYOK key (Groq, NVIDIA NIM, OpenAI,
 * Anthropic, OpenRouter, Gemini) and ranks lightweight / low-token models first.
 * Also backs dynamic per-call model resolution with a 1h TTL cache so chat calls always use
 * a model the provider actually serves (self-heals provider deprecations).
 */
@Service
public class LlmModelCatalogService {

    private static final Logger log = LoggerFactory.getLogger(LlmModelCatalogService.class);
    private static final int MAX_MODELS_RETURNED = 60;
    private static final List<String> NON_CHAT_MARKERS = List.of(
            "whisper", "tts", "embed", "embedding", "moderation", "dall-e", "image",
            "audio", "realtime", "sora", "babbage", "davinci", "guard", "rerank", "ocr", "translate");

    private record CachedModel(Instant expiresAt, String modelId) { }

    /** Shared resolution cache keyed by "PROVIDER:keyHash"; 1h TTL, invalidated on 404. */
    private static final Map<String, CachedModel> RESOLUTION_CACHE = new ConcurrentHashMap<>();
    private static final Duration RESOLUTION_TTL = Duration.ofHours(1);
    private static volatile RestClient sharedHttp;

    public record DiscoveredModelDto(String id, boolean lightweight) {
    }

    public record ModelCatalogResponse(
            String provider,
            String recommendedModel,
            List<DiscoveredModelDto> models
    ) {
    }

    private final RestClient http;

    public LlmModelCatalogService() {
        this.http = MultiProviderLlmClient.buildClient();
    }

    LlmModelCatalogService(RestClient http) {
        this.http = http;
    }

    /**
     * Dynamically resolves a valid chat model from the provider's live /models endpoint.
     * Returns the top-ranked lightweight model id, or "" when discovery fails (caller then
     * falls back to {@link MultiProviderLlmClient#defaultFastModel}). Best-effort only.
     */
    static String resolveChatModel(Provider provider, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) return "";
        String trimmed = apiKey.trim();
        String cacheKey = provider.name() + ":" + Integer.toHexString(trimmed.hashCode());
        CachedModel hit = RESOLUTION_CACHE.get(cacheKey);
        if (hit != null && Instant.now().isBefore(hit.expiresAt())) return hit.modelId();
        try {
            List<DiscoveredModelDto> ranked = rankChatModels(
                    provider, extractModelIds(provider, fetchModelsVia(sharedHttp(), provider, trimmed)));
            String chosen = ranked.isEmpty() ? "" : ranked.get(0).id();
            if (!chosen.isBlank()) {
                RESOLUTION_CACHE.put(cacheKey, new CachedModel(Instant.now().plus(RESOLUTION_TTL), chosen));
            }
            return chosen;
        } catch (RuntimeException ex) {
            log.warn("Dynamic model resolution failed for {}: {}", provider, ex.getClass().getSimpleName());
            return "";
        }
    }

    /** Drops cached resolutions for a provider so the next call re-discovers live models. */
    static void invalidateResolution(Provider provider) {
        RESOLUTION_CACHE.keySet().removeIf(key -> key.startsWith(provider.name() + ":"));
    }

    private static RestClient sharedHttp() {
        RestClient c = sharedHttp;
        if (c == null) {
            synchronized (LlmModelCatalogService.class) {
                if (sharedHttp == null) sharedHttp = MultiProviderLlmClient.buildClient();
                c = sharedHttp;
            }
        }
        return c;
    }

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
        return fetchModelsVia(http, provider, apiKey);
    }

    private static JsonNode fetchModelsVia(RestClient client, Provider provider, String apiKey) {
        return switch (provider) {
            case GROQ -> client.get().uri("https://api.groq.com/openai/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case NVIDIA -> client.get().uri("https://integrate.api.nvidia.com/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case OPENAI -> client.get().uri("https://api.openai.com/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case OPENROUTER -> client.get().uri("https://openrouter.ai/api/v1/models")
                    .header("Authorization", "Bearer " + apiKey).retrieve().body(JsonNode.class);
            case ANTHROPIC -> client.get().uri("https://api.anthropic.com/v1/models")
                    .header("x-api-key", apiKey).header("anthropic-version", "2023-06-01")
                    .retrieve().body(JsonNode.class);
            case GEMINI -> client.get().uri("https://generativelanguage.googleapis.com/v1beta/models")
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
