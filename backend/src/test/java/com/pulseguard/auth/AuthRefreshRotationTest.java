package com.pulseguard.auth;

import jakarta.servlet.http.Cookie;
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

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private JwtDecoder jwtDecoder;
    @Autowired(required = false)
    private org.springframework.boot.kafka.autoconfigure.KafkaProperties kafkaProperties;

    @BeforeEach
    void cleanDb() {
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void registersUserLogsInAndEnforcesDuplicateConflict() throws Exception {
        MvcResult regResult = registerUser("Owner@PulseGuard.dev", "Owner Dev");
        JsonNode regJson = jsonMapper.readTree(regResult.getResponse().getContentAsString());
        String accessToken = regJson.get("accessToken").asString();
        Jwt decoded = jwtDecoder.decode(accessToken);
        assertThat(decoded.getSubject()).isNotBlank();
        assertThat(decoded.getClaimAsString("email")).isEqualTo("owner@pulseguard.dev");
        assertThat(regJson.get("user").get("monitorQuota").asInt()).isEqualTo(25);
        assertThat(regJson.get("expiresInSeconds").asInt()).isEqualTo(900);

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

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authPayload("owner@pulseguard.dev", "StrongPassword123!", "Owner Dev")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@pulseguard.dev\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void rotatesRefreshTokenAndRevokesSessionFamilyOnReplay() throws Exception {
        Cookie cookie1 = registerUser("rotate@pulseguard.dev", "Rotate User").getResponse().getCookie("pg_refresh");
        assertThat(cookie1).isNotNull();

        MvcResult refResult = mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();

        Cookie cookie2 = refResult.getResponse().getCookie("pg_refresh");
        assertThat(cookie2).isNotNull();
        assertThat(cookie2.getValue()).isNotEqualTo(cookie1.getValue());

        assertThat(refreshSessionRepository.findAll()).hasSize(2).allSatisfy(session -> {
            assertThat(session.getTokenHash()).hasSize(64);
            assertThat(session.getTokenHash()).isNotEqualTo(cookie1.getValue());
            assertThat(session.getTokenHash()).isNotEqualTo(cookie2.getValue());
        });

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie1))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie2))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));
    }

    @Test
    void logoutRevokesRefreshSession() throws Exception {
        Cookie refreshCookie = registerUser("logout@pulseguard.dev", "Logout User").getResponse().getCookie("pg_refresh");
        assertThat(refreshCookie).isNotNull();

        mockMvc.perform(post("/api/v1/auth/logout").cookie(refreshCookie))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshTokenDoesNotRevokeOtherActiveSessionsAndKafkaTestProfileIsIsolated() throws Exception {
        Cookie activeRefresh = registerUser("expiry@pulseguard.dev", "Expiry User").getResponse().getCookie("pg_refresh");
        assertThat(activeRefresh).isNotNull();
        UserEntity user = userRepository.findByEmailIgnoreCase("expiry@pulseguard.dev").orElseThrow();

        String expiredRaw = "expired-stale-token-value-123456";
        Instant past = Instant.now().minus(10, ChronoUnit.DAYS);
        refreshSessionRepository.save(new RefreshSessionEntity(
                user.getId(), AuthService.sha256Hex(expiredRaw), past.plus(7, ChronoUnit.DAYS), past));

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/auth/refresh")
                            .cookie(new Cookie(RefreshCookieHelper.COOKIE_NAME, expiredRaw)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        }

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(activeRefresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        assertThat(kafkaProperties).isNotNull();
        assertThat(kafkaProperties.getProperties()).containsEntry("security.protocol", "PLAINTEXT");
        assertThat(kafkaProperties.getSsl().getTrustStoreLocation()).isNull();
    }

    private MvcResult registerUser(String email, String displayName) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authPayload(email, "StrongPassword123!", displayName)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();
    }

    private static String authPayload(String email, String password, String displayName) {
        return """
                {"email":"%s","password":"%s","displayName":"%s"}
                """.formatted(email, password, displayName);
    }
}
