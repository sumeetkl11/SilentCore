package com.pulseguard.ai;

import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MultiProviderLlmClientTest {

    @Test
    void detectsSupportedLlmProvidersFromByokKeyPrefixes() {
        assertThat(MultiProviderLlmClient.detectProvider("sk-ant-api03-1234567890")).isEqualTo(Provider.ANTHROPIC);
        assertThat(MultiProviderLlmClient.detectProvider("gsk_1234567890abcdef")).isEqualTo(Provider.GROQ);
        assertThat(MultiProviderLlmClient.detectProvider("sk-or-v1-1234567890")).isEqualTo(Provider.OPENROUTER);
        assertThat(MultiProviderLlmClient.detectProvider("sk-proj-1234567890abcd")).isEqualTo(Provider.OPENAI);
        assertThat(MultiProviderLlmClient.detectProvider("AIzaSyD-1234567890abcd")).isEqualTo(Provider.GEMINI);
    }
}
