package com.pulseguard.ai;

import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.common.PulseGuardException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MultiProviderLlmClientTest {

    @Test
    void detectsSupportedLlmProvidersFromByokKeyPrefixes() {
        assertThat(MultiProviderLlmClient.detectProvider("sk-ant-api03-1234567890")).isEqualTo(Provider.ANTHROPIC);
        assertThat(MultiProviderLlmClient.detectProvider("gsk_1234567890abcdef")).isEqualTo(Provider.GROQ);
        assertThat(MultiProviderLlmClient.detectProvider("nvapi-1234567890abcdef")).isEqualTo(Provider.NVIDIA);
        assertThat(MultiProviderLlmClient.detectProvider("sk-or-v1-1234567890")).isEqualTo(Provider.OPENROUTER);
        assertThat(MultiProviderLlmClient.detectProvider("sk-proj-1234567890abcd")).isEqualTo(Provider.OPENAI);
        assertThat(MultiProviderLlmClient.detectProvider("AIzaSyD-1234567890abcd")).isEqualTo(Provider.GEMINI);
    }

    @Test
    void resolvesExplicitProviderAndRejectsUnknownProvider() {
        assertThat(MultiProviderLlmClient.resolveProvider("nvidia", "custom-key-format-12345"))
                .isEqualTo(Provider.NVIDIA);
        assertThat(MultiProviderLlmClient.resolveProvider("AUTO", "gsk_1234567890abcdef"))
                .isEqualTo(Provider.GROQ);
        assertThatThrownBy(() -> MultiProviderLlmClient.resolveProvider("xai-grok", "key-1234"))
                .isInstanceOf(PulseGuardException.class)
                .hasMessageContaining("Unsupported LLM provider");
    }

    @Test
    void usesLightweightLowTokenDefaultsAndMapsHttpFailuresSafely() {
        assertThat(MultiProviderLlmClient.defaultFastModel(Provider.GROQ)).isEqualTo("llama-3.1-8b-instant");
        assertThat(MultiProviderLlmClient.defaultFastModel(Provider.NVIDIA)).isEqualTo("meta/llama-3.1-8b-instruct");

        assertThat(MultiProviderLlmClient.mapHttpFailure(Provider.NVIDIA, "meta/llama-3.1-8b-instruct", 401).getMessage())
                .contains("NVIDIA")
                .contains("HTTP 401");
        assertThat(MultiProviderLlmClient.mapHttpFailure(Provider.GROQ, "bad-model", 404).getMessage())
                .contains("bad-model")
                .contains("HTTP 404");
        assertThat(MultiProviderLlmClient.mapHttpFailure(Provider.GROQ, "llama-3.1-8b-instant", 429).getMessage())
                .contains("quota exceeded");
    }
}
