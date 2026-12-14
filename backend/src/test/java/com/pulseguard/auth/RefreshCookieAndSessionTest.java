package com.pulseguard.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RefreshCookieAndSessionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;

    @Autowired private RefreshCookieHelper refreshCookieHelper;
    @Autowired private AuthService authService;

    @BeforeEach
    void cleanDb() {
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void loginAndRegisterSetHttpOnlyRefreshCookieWithoutJsonRefreshToken() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.USER_AGENT, "PulseGuardTestBrowser/1.0")
                        .header("X-Forwarded-For", "198.51.100.42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cookie@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"Cookie User\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();

        assertRefreshCookieHeader(reg.getResponse().getHeader(HttpHeaders.SET_COOKIE));
        Cookie cookie1 = reg.getResponse().getCookie("pg_refresh");
        assertThat(cookie1).isNotNull();
        assertThat(cookie1.isHttpOnly()).isTrue();
        assertThat(cookie1.getPath()).isEqualTo("/api/v1/auth");

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.USER_AGENT, "Safari/18.0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cookie@pulseguard.dev\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();

        assertRefreshCookieHeader(login.getResponse().getHeader(HttpHeaders.SET_COOKIE));
        assertThat(refreshSessionRepository.findAll()).hasSize(2);
    }

    @Test
    void refreshRotatesCookieAndRejectsMismatchedOrigin() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"origin@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"Origin User\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookie1 = reg.getResponse().getCookie("pg_refresh");
        assertThat(cookie1).isNotNull();

        // Cross-origin CSRF attack rejected with 403 by CorsFilter (Origin) and RefreshCookieHelper (Referer / Origin)
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .cookie(cookie1))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .cookie(cookie1))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.REFERER, "https://evil.example/csrf.html")
                        .cookie(cookie1))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.REFERER, "https://evil.example/csrf.html")
                        .cookie(cookie1))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        var badOriginReq = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        badOriginReq.addHeader(HttpHeaders.ORIGIN, "https://evil.example");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> refreshCookieHelper.assertValidOrigin(badOriginReq))
                .isInstanceOf(com.pulseguard.common.PulseGuardException.class)
                .extracting(ex -> ((com.pulseguard.common.PulseGuardException) ex).getErrorCode())
                .isEqualTo(com.pulseguard.common.PulseGuardException.ErrorCode.ACCESS_DENIED);

        // Matching origin succeeds and rotates cookie
        MvcResult ref = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.USER_AGENT, "RotatedAgent/2.0")
                        .cookie(cookie1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn();

        Cookie cookie2 = ref.getResponse().getCookie("pg_refresh");
        assertThat(cookie2).isNotNull();
        assertThat(cookie2.getValue()).isNotEqualTo(cookie1.getValue());
        assertRefreshCookieHeader(ref.getResponse().getHeader(HttpHeaders.SET_COOKIE));

        // Reusing old cookie triggers TOKEN_REUSED
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .cookie(cookie1))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("TOKEN_REUSED"));
    }

    @Test
    void sessionListDeleteRevokeAllAndAccountDeleteEnforceOwnership() throws Exception {
        MvcResult userAReg = mockMvc.perform(post("/api/v1/auth/register")
                        .with(req -> { req.setRemoteAddr("198.51.100.10"); return req; })
                        .header(HttpHeaders.USER_AGENT, "Device-A1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"usera@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"User A\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenA = jsonMapper.readTree(userAReg.getResponse().getContentAsString()).get("accessToken").asString();
        Cookie cookieA1 = userAReg.getResponse().getCookie("pg_refresh");

        MvcResult userALogin2 = mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.USER_AGENT, "Device-A2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"usera@pulseguard.dev\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookieA2 = userALogin2.getResponse().getCookie("pg_refresh");

        MvcResult userBReg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"userb@pulseguard.dev\",\"password\":\"StrongPassword123!\",\"displayName\":\"User B\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenB = jsonMapper.readTree(userBReg.getResponse().getContentAsString()).get("accessToken").asString();

        // List active sessions for User A (cookieA2 marked current)
        MvcResult listRes = mockMvc.perform(get("/api/v1/auth/sessions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .cookie(cookieA2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();

        JsonNode sessions = jsonMapper.readTree(listRes.getResponse().getContentAsString());
        UUID currentId = null;
        UUID otherId = null;
        for (JsonNode node : sessions) {
            if (node.get("current").asBoolean()) {
                currentId = UUID.fromString(node.get("id").asString());
                assertThat(node.get("userAgent").asString()).contains("Device-A2");
            } else {
                otherId = UUID.fromString(node.get("id").asString());
                assertThat(node.get("userAgent").asString()).contains("Device-A1");
                assertThat(node.get("ipSummary").asString()).contains("198.51.100");
            }
        }
        assertThat(currentId).isNotNull();
        assertThat(otherId).isNotNull();

        // User B cannot revoke User A's session
        mockMvc.perform(delete("/api/v1/auth/sessions/" + otherId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // User A revokes Device-A1
        mockMvc.perform(delete("/api/v1/auth/sessions/" + otherId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookieA1))
                .andExpect(status().isUnauthorized());

        // Revoke-all revokes remaining Device-A2 session and clears cookie
        MvcResult revokeAll = mockMvc.perform(post("/api/v1/auth/sessions/revoke-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(revokeAll.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookieA2))
                .andExpect(status().isUnauthorized());

        // Account deletion requires valid password
        mockMvc.perform(post("/api/v1/auth/account/delete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        MvcResult deleted = mockMvc.perform(post("/api/v1/auth/account/delete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"StrongPassword123!\"}"))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(deleted.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        assertThat(userRepository.findByEmailIgnoreCase("usera@pulseguard.dev")).isEmpty();
        assertThat(userRepository.findByEmailIgnoreCase("userb@pulseguard.dev")).isPresent();

        // Passwordless OAuth2 user deletes account via confirmEmail
        UserEntity oauthUser = userRepository.save(new UserEntity(
                "oauth@pulseguard.dev", null, "OAuth User", 25, java.time.Instant.now()));
        String oauthRefresh = authService.issueRefreshSessionForUser(oauthUser.getId(), RefreshCookieHelper.RequestMetadata.EMPTY);
        String oauthToken = authService.refresh(oauthRefresh, RefreshCookieHelper.RequestMetadata.EMPTY).response().accessToken();

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oauthToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasPassword").value(false));

        mockMvc.perform(post("/api/v1/auth/account/delete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + oauthToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmEmail\":\"wrong@pulseguard.dev\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));

        MvcResult oauthDeleted = mockMvc.perform(post("/api/v1/auth/account/delete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + oauthToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmEmail\":\"OAUTH@pulseguard.dev\"}"))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(oauthDeleted.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        assertThat(userRepository.findByEmailIgnoreCase("oauth@pulseguard.dev")).isEmpty();
    }

    private static void assertRefreshCookieHeader(String setCookie) {
        assertThat(setCookie).isNotBlank();
        List<String> parts = List.of(setCookie.split(";"));
        assertThat(setCookie).contains("pg_refresh=");
        assertThat(setCookie).contains("HttpOnly");
        assertThat(setCookie).contains("SameSite=Lax");
        assertThat(setCookie).contains("Path=/api/v1/auth");
        assertThat(parts).isNotEmpty();
    }
}
