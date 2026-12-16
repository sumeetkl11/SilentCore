package com.pulseguard.ai;

import com.pulseguard.ai.GeminiClientAdapter.AssistantReplyResult;
import com.pulseguard.ai.LlmModelCatalogService.DiscoveredModelDto;
import com.pulseguard.ai.LlmModelCatalogService.ModelCatalogResponse;
import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ByokModelRoutingAndDiscoveryTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private AiUsageLogRepository aiUsageLogRepository;

    @MockitoBean private GeminiClientAdapter geminiClientAdapter;
    @MockitoBean private LlmModelCatalogService modelCatalogService;

    private String token;

    @BeforeEach
    void setUp() {
        aiUsageLogRepository.deleteAll();
        userRepository.deleteAll();
        UserEntity user = userRepository.save(new UserEntity("byok@silentcore.dev", "hash", "ByokUser", 25, Instant.now()));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString()).claim("email", user.getEmail())
                .issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @Test
    void savesCustomProviderAndModelDiscoversWithSavedKeyAndRoutesAssistant() throws Exception {
        String nvidiaKey = "nvapi-TestNvidiaKeyForDiscovery1234";

        mockMvc.perform(put("/api/v1/settings/ai-key")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"apiKey":"%s","provider":"NVIDIA","model":"nvidia/llama-3.1-nemotron-70b-instruct"}
                                """.formatted(nvidiaKey)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.provider").value("NVIDIA"))
                .andExpect(jsonPath("$.model").value("nvidia/llama-3.1-nemotron-70b-instruct"));

        mockMvc.perform(get("/api/v1/settings/ai-key").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("NVIDIA"))
                .andExpect(jsonPath("$.model").value("nvidia/llama-3.1-nemotron-70b-instruct"));

        when(modelCatalogService.discoverModels(eq(nvidiaKey), eq(null)))
                .thenReturn(new ModelCatalogResponse("NVIDIA", "meta/llama-3.1-8b-instruct", List.of(
                        new DiscoveredModelDto("meta/llama-3.1-8b-instruct", true),
                        new DiscoveredModelDto("nvidia/llama-3.1-nemotron-70b-instruct", false))));

        mockMvc.perform(post("/api/v1/settings/ai-key/models")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("NVIDIA"))
                .andExpect(jsonPath("$.recommendedModel").value("meta/llama-3.1-8b-instruct"))
                .andExpect(jsonPath("$.models[0].lightweight").value(true));

        when(geminiClientAdapter.generateAssistantReply(
                anyString(), anyString(), eq(nvidiaKey), eq("NVIDIA"), eq("nvidia/llama-3.1-nemotron-70b-instruct")))
                .thenReturn(new AssistantReplyResult("Routed to selected NVIDIA model.", 20, 10, "nvidia/llama-3.1-nemotron-70b-instruct"));

        mockMvc.perform(post("/api/v1/ai/assistant")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"HELP_GUIDE\",\"question\":\"How do I use Keep-Alive?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelName").value("nvidia/llama-3.1-nemotron-70b-instruct"))
                .andExpect(jsonPath("$.usedByokKey").value(true));
    }
}
