package com.pulseguard.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthRefreshRotationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshSessionRepository refreshSessionRepository;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired(required = false)
    private org.springframework.boot.kafka.autoconfigure.KafkaProperties kafkaProperties;

    @BeforeEach
    void cleanDb() {
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void registersUserLogsInAndEnforcesDuplicateConflict() throws Exception {
        JsonNode regJson = registerUser("Owner@PulseGuard.dev", "Owner Dev");
        String accessToken = regJson.get("accessToken").asString();
        Jwt decoded = jwtDecoder.decode(accessToken);
        assertThat(decoded.getSubject()).isNotBlank();
        assertThat(decoded.getClaimAsString("email")).isEqualTo("owner@pulseguard.dev");
        assertThat(regJson.get("user").get("monitorQuota").asInt()).isEqualTo(25);
        assertThat(regJson.get("expiresInSeconds").asInt()).isEqualTo(900);

        // Protected endpoint rejects missing/invalid token with RFC 7807 ProblemDetail
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/me"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer malformed.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("owner@pulseguard.dev"));

        // Duplicate registration yields 409 CONFLICT
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authPayload("owner@pulseguard.dev", "StrongPassword123!", "Owner Dev")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));

        // Invalid password yields 401 INVALID_CREDENTIALS
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@pulseguard.dev\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void rotatesRefreshTokenAndRevokesSessionFamilyOnReplay() throws Exception {
        String refresh1 = registerUser("rotate@pulseguard.dev", "Rotate User").get("refreshToken").asString();

        MvcResult refResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        String refresh2 = jsonMapper.readTree(refResult.getResponse().getContentAsString())
                .get("refreshToken").asString();
        assertThat(refresh2).isNotEqualTo(refresh1);

        assertThat(refreshSessionRepository.findAll()).hasSize(2).allSatisfy(session -> {
            assertThat(session.getTokenHash()).hasSize(64);
            assertThat(session.getTokenHash()).isNotEqualTo(refresh1);
            assertThat(session.getTokenHash()).isNotEqualTo(refresh2);
        });

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));
    }

    @Test
    void logoutRevokesRefreshSession() throws Exception {
        String refresh = registerUser("logout@pulseguard.dev", "Logout User").get("refreshToken").asString();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshTokenDoesNotRevokeOtherActiveSessionsAndKafkaTestProfileIsIsolated() throws Exception {
        String activeRefresh = registerUser("expiry@pulseguard.dev", "Expiry User").get("refreshToken").asString();
        UserEntity user = userRepository.findByEmailIgnoreCase("expiry@pulseguard.dev").orElseThrow();

        String expiredRaw = "expired-stale-token-value-123456";
        Instant past = Instant.now().minus(10, ChronoUnit.DAYS);
        refreshSessionRepository.save(new RefreshSessionEntity(
                user.getId(), AuthService.sha256Hex(expiredRaw), past.plus(7, ChronoUnit.DAYS), past));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/auth/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"refreshToken\":\"" + expiredRaw + "\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        }

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + activeRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        assertThat(kafkaProperties).isNotNull();
        assertThat(kafkaProperties.getProperties()).containsEntry("security.protocol", "PLAINTEXT");
        assertThat(kafkaProperties.getSsl().getTrustStoreLocation()).isNull();
    }

    private JsonNode registerUser(String email, String displayName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authPayload(email, "StrongPassword123!", displayName)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString());
    }

    private static String authPayload(String email, String password, String displayName) {
        return """
                {"email":"%s","password":"%s","displayName":"%s"}
                """.formatted(email, password, displayName);
    }
}
