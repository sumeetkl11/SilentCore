package com.pulseguard.ai;

import com.pulseguard.ai.GeminiClientAdapter.AssistantReplyResult;
import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Ordered pool of free/server LLM API keys (Groq, NVIDIA NIM, OpenRouter, Gemini, plus
 * comma-separated PULSEGUARD_AI_FALLBACK_KEYS) with automatic cooldown and failover.
 */
final class ServerLlmFallbackChain {

    private static final Logger log = LoggerFactory.getLogger(ServerLlmFallbackChain.class);
    private static final Duration RATE_LIMIT_COOLDOWN = Duration.ofSeconds(60);
    private static final Duration AUTH_ERROR_COOLDOWN = Duration.ofMinutes(5);

    record Candidate(Provider provider, String apiKey, String model, AtomicReference<Instant> cooldownUntil) {
        Candidate(Provider provider, String apiKey, String model) {
            this(provider, apiKey, model, new AtomicReference<>(Instant.EPOCH));
        }
    }

    private final List<Candidate> candidates;

    private ServerLlmFallbackChain(List<Candidate> candidates) {
        this.candidates = List.copyOf(candidates);
    }

    static ServerLlmFallbackChain fromKeys(
            String groqKey, String groqModel,
            String nvidiaKey, String nvidiaModel,
            String openRouterKey, String openRouterModel,
            String geminiKey, String geminiModel,
            String extraFallbackKeysCsv) {
        List<Candidate> list = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();

        addCandidate(list, seenKeys, Provider.GROQ, groqKey, groqModel);
        addCandidate(list, seenKeys, Provider.NVIDIA, nvidiaKey, nvidiaModel);
        addCandidate(list, seenKeys, Provider.OPENROUTER, openRouterKey, openRouterModel);
        addCandidate(list, seenKeys, Provider.GEMINI, geminiKey, geminiModel);

        if (extraFallbackKeysCsv != null && !extraFallbackKeysCsv.isBlank()) {
            for (String token : extraFallbackKeysCsv.split(",")) {
                String k = token.trim();
                if (k.isBlank()) continue;
                Provider p = MultiProviderLlmClient.detectProvider(k);
                String m = (p == Provider.GEMINI && geminiModel != null && !geminiModel.isBlank())
                        ? geminiModel.trim()
                        : MultiProviderLlmClient.defaultFastModel(p);
                addCandidate(list, seenKeys, p, k, m);
            }
        }
        return new ServerLlmFallbackChain(list);
    }

    private static void addCandidate(
            List<Candidate> list, Set<String> seenKeys, Provider provider, String rawKey, String rawModel) {
        if (rawKey == null || rawKey.isBlank()) return;
        String trimmed = rawKey.trim();
        if (!seenKeys.add(trimmed)) return;
        String model = (rawModel != null && !rawModel.isBlank())
                ? rawModel.trim()
                : MultiProviderLlmClient.defaultFastModel(provider);
        list.add(new Candidate(provider, trimmed, model));
    }

    boolean isEmpty() {
        return candidates.isEmpty();
    }

    List<Candidate> candidates() {
        return candidates;
    }

    String primaryModelOr(String fallback) {
        return candidates.isEmpty() ? fallback : candidates.get(0).model();
    }

    boolean hasProvider(Provider provider) {
        return candidates.stream().anyMatch(c -> c.provider() == provider);
    }

    String firstKeyFor(Provider provider) {
        return candidates.stream()
                .filter(c -> c.provider() == provider)
                .map(Candidate::apiKey)
                .findFirst()
                .orElse("");
    }

    AssistantReplyResult executeWithFallback(
            Function<Candidate, AssistantReplyResult> invoker,
            Instant now) {
        if (candidates.isEmpty()) {
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    "AI assistant is disabled because no server LLM API key is configured");
        }
        List<Candidate> active = candidates.stream()
                .filter(c -> !now.isBefore(c.cooldownUntil().get()))
                .toList();
        List<Candidate> attemptOrder = active.isEmpty() ? candidates : active;

        PulseGuardException lastFailure = null;
        for (Candidate c : attemptOrder) {
            try {
                return invoker.apply(c);
            } catch (PulseGuardException ex) {
                lastFailure = ex;
                Duration cooldown = isAuthRejection(ex.getMessage()) ? AUTH_ERROR_COOLDOWN : RATE_LIMIT_COOLDOWN;
                c.cooldownUntil().set(now.plus(cooldown));
                log.warn("Server LLM candidate {} ({}) failed; cooling down {}s and falling back",
                        c.provider(), c.model(), cooldown.toSeconds());
            } catch (RuntimeException ex) {
                lastFailure = new PulseGuardException(
                        ErrorCode.AI_DISABLED,
                        c.provider() + " request failed: " + ex.getClass().getSimpleName());
                c.cooldownUntil().set(now.plus(RATE_LIMIT_COOLDOWN));
                log.warn("Server LLM candidate {} ({}) threw {}; falling back",
                        c.provider(), c.model(), ex.getClass().getSimpleName());
            }
        }
        if (candidates.size() > 1) {
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    "All configured free server AI providers failed or hit rate limits; add your own BYOK key in Settings or retry shortly.");
        }
        throw lastFailure != null
                ? lastFailure
                : new PulseGuardException(ErrorCode.AI_DISABLED, "AI assistant request failed; core monitoring remains unaffected.");
    }

    private static boolean isAuthRejection(String msg) {
        return msg != null && (msg.contains("HTTP 401") || msg.contains("HTTP 403"));
    }
}
