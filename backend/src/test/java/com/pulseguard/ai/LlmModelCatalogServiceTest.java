package com.pulseguard.ai;

import com.pulseguard.ai.LlmModelCatalogService.ModelCatalogResponse;
import com.pulseguard.common.PulseGuardException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LlmModelCatalogServiceTest {

    @Test
    void discoversNvidiaModelsFiltersNonChatAndRanksLightweightFirst() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LlmModelCatalogService service = new LlmModelCatalogService(builder.build());

        server.expect(requestTo("https://integrate.api.nvidia.com/v1/models"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer nvapi-test-secret-12345678"))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {"id": "nvidia/llama-3.1-nemotron-70b-instruct"},
                            {"id": "nvidia/nv-embedqa-e5-v5"},
                            {"id": "meta/llama-3.1-8b-instruct"},
                            {"id": "openai/whisper-large-v3"},
                            {"id": "mistralai/mistral-7b-instruct-v0.3"}
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        ModelCatalogResponse res = service.discoverModels("nvapi-test-secret-12345678", null);
        server.verify();

        assertThat(res.provider()).isEqualTo("NVIDIA");
        assertThat(res.recommendedModel()).isEqualTo("meta/llama-3.1-8b-instruct");
        assertThat(res.models()).extracting(LlmModelCatalogService.DiscoveredModelDto::id)
                .containsExactly(
                        "meta/llama-3.1-8b-instruct",
                        "mistralai/mistral-7b-instruct-v0.3",
                        "nvidia/llama-3.1-nemotron-70b-instruct")
                .doesNotContain("nvidia/nv-embedqa-e5-v5", "openai/whisper-large-v3");
        assertThat(res.models().get(0).lightweight()).isTrue();
    }

    @Test
    void discoversGeminiModelsUsingHeaderWithoutExposingKeyInUrl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LlmModelCatalogService service = new LlmModelCatalogService(builder.build());

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("x-goog-api-key", "AIzaTestSecretKey987654321"))
                .andRespond(withSuccess("""
                        {
                          "models": [
                            {"name": "models/gemini-2.5-pro", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/gemini-embedding-001", "supportedGenerationMethods": ["embedContent"]},
                            {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]}
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        ModelCatalogResponse res = service.discoverModels("AIzaTestSecretKey987654321", "AUTO");
        server.verify();

        assertThat(res.provider()).isEqualTo("GEMINI");
        assertThat(res.recommendedModel()).isEqualTo("gemini-2.5-flash");
        assertThat(res.models()).extracting(LlmModelCatalogService.DiscoveredModelDto::id)
                .containsExactly("gemini-2.5-flash", "gemini-2.5-pro");
    }

    @Test
    void rejectsUnauthorizedKeyCleanlyWithoutLeakingSecret() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LlmModelCatalogService service = new LlmModelCatalogService(builder.build());
        String secret = "gsk_invalid_secret_987654321";

        server.expect(requestTo("https://api.groq.com/openai/v1/models"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> service.discoverModels(secret, null))
                .isInstanceOf(PulseGuardException.class)
                .satisfies(ex -> {
                    assertThat(ex.getMessage()).contains("API key was rejected by GROQ").contains("HTTP 401");
                    assertThat(ex.getMessage()).doesNotContain(secret);
                });
        server.verify();
    }
}
