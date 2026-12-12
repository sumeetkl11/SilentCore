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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @BeforeEach
    void cleanDb() {
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void registersUserLogsInAndEnforcesDuplicateConflict() throws Exception {
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "Owner@PulseGuard.dev",
                                  "password": "StrongPassword123!",
                                  "displayName": "Owner Dev"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresInSeconds").value(900))
                .andExpect(jsonPath("$.user.email").value("owner@pulseguard.dev"))
                .andExpect(jsonPath("$.user.monitorQuota").value(25))
                .andReturn();

        JsonNode regJson = jsonMapper.readTree(regResult.getResponse().getContentAsString());
        String accessToken = regJson.get("accessToken").asString();
        Jwt decoded = jwtDecoder.decode(accessToken);
        assertThat(decoded.getSubject()).isNotBlank();
        assertThat(decoded.getClaimAsString("email")).isEqualTo("owner@pulseguard.dev");

        // Protected endpoint rejects missing token and accepts valid Bearer JWT
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("owner@pulseguard.dev"));

        // Duplicate registration yields 409 CONFLICT
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "owner@pulseguard.dev",
                                  "password": "StrongPassword123!",
                                  "displayName": "Owner Dev"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("CONFLICT"));

        // Invalid password yields 401 INVALID_CREDENTIALS
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "owner@pulseguard.dev",
                                  "password": "WrongPassword!"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void rotatesRefreshTokenAndRevokesSessionFamilyOnReplay() throws Exception {
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "rotate@pulseguard.dev",
                                  "password": "StrongPassword123!",
                                  "displayName": "Rotate User"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String refresh1 = jsonMapper.readTree(regResult.getResponse().getContentAsString())
                .get("refreshToken").asString();

        // First refresh rotates refresh1 -> refresh2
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

        // Verify DB stores SHA-256 hex hashes (64 chars), never raw tokens
        assertThat(refreshSessionRepository.findAll())
                .hasSize(2)
                .allSatisfy(session -> {
                    assertThat(session.getTokenHash()).hasSize(64);
                    assertThat(session.getTokenHash()).isNotEqualTo(refresh1);
                    assertThat(session.getTokenHash()).isNotEqualTo(refresh2);
                });

        // Replaying stale refresh1 triggers TOKEN_REUSED and revokes active refresh2
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh1 + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));

        // Active refresh2 must now also be revoked
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh2 + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));
    }

    @Test
    void logoutRevokesRefreshSession() throws Exception {
        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "logout@pulseguard.dev",
                                  "password": "StrongPassword123!",
                                  "displayName": "Logout User"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String refresh = jsonMapper.readTree(regResult.getResponse().getContentAsString())
                .get("refreshToken").asString();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }
}
