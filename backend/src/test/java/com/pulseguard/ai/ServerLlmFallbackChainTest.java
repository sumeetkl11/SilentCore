package com.pulseguard.ai;

import com.pulseguard.ai.GeminiClientAdapter.AssistantReplyResult;
import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServerLlmFallbackChainTest {

    @Test
    void buildsOrderedPoolAndDeduplicatesExtraFallbackCsvKeys() {
        ServerLlmFallbackChain chain = ServerLlmFallbackChain.fromKeys(
                "gsk_primary_12345678", "llama-3.1-8b-instant",
                "nvapi-secondary-123456", "",
                "", "",
                "AIzaGeminiKey123456789", "gemini-2.5-flash",
                "gsk_primary_12345678, sk-or-backup-12345678");

        assertThat(chain.candidates()).extracting(ServerLlmFallbackChain.Candidate::provider)
                .containsExactly(Provider.GROQ, Provider.NVIDIA, Provider.GEMINI, Provider.OPENROUTER);
        assertThat(chain.primaryModelOr("fallback")).isEqualTo("llama-3.1-8b-instant");
    }

    @Test
    void failsOverAutomaticallyOnRateLimitAndSkipsCoolingCandidateOnNextCall() {
        ServerLlmFallbackChain chain = ServerLlmFallbackChain.fromKeys(
                "gsk_rate_limited_1234", "llama-3.1-8b-instant",
                "nvapi-healthy-1234567", "meta/llama-3.1-8b-instruct",
                "", "", "", "", "");

        List<Provider> called = new ArrayList<>();
        Instant t0 = Instant.parse("2026-12-16T15:00:00Z");

        AssistantReplyResult first = chain.executeWithFallback(c -> {
            called.add(c.provider());
            if (c.provider() == Provider.GROQ) {
                throw new PulseGuardException(ErrorCode.AI_DISABLED, "GROQ rate limit or quota exceeded (HTTP 429).");
            }
            return new AssistantReplyResult("Recovered via NVIDIA", 15, 8, c.model());
        }, t0);

        assertThat(first.answer()).isEqualTo("Recovered via NVIDIA");
        assertThat(called).containsExactly(Provider.GROQ, Provider.NVIDIA);

        called.clear();
        chain.executeWithFallback(c -> {
            called.add(c.provider());
            return new AssistantReplyResult("Direct NVIDIA while Groq cools", 10, 5, c.model());
        }, t0.plusSeconds(10));

        assertThat(called).containsExactly(Provider.NVIDIA);
    }

    @Test
    void throwsClearErrorWithoutLeakingKeysWhenAllCandidatesFail() {
        String k1 = "gsk_secret_one_123456";
        String k2 = "AIzaSecretTwo12345678";
        ServerLlmFallbackChain chain = ServerLlmFallbackChain.fromKeys(
                k1, "llama-3.1-8b-instant", "", "", "", "", k2, "gemini-2.5-flash", "");

        assertThatThrownBy(() -> chain.executeWithFallback(c -> {
            throw new RuntimeException("Upstream failed for key " + c.apiKey());
        }, Instant.now()))
                .isInstanceOf(PulseGuardException.class)
                .satisfies(ex -> {
                    assertThat(ex.getMessage())
                            .contains("All configured free server AI providers failed")
                            .doesNotContain(k1)
                            .doesNotContain(k2);
                });
    }
}
