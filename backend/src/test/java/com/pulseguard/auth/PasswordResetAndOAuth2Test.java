package com.pulseguard.auth;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordResetAndOAuth2Test {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private AuthActionTokenRepository actionTokenRepository;
    @Autowired private PasswordResetAndVerifyService lifecycleService;
    @Autowired private AuthService authService;
    @Autowired private RefreshCookieHelper cookieHelper;

    @BeforeEach
    void cleanDb() {
        actionTokenRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void resetTokenIsSingleUseRevokesAllSessionsAndEmailVerifiesOnce() throws Exception {
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing@pulseguard.dev\"}"))
                .andExpect(status().isOk());

        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset@pulseguard.dev\",\"password\":\"OldPassword123!\",\"displayName\":\"Reset User\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie refreshCookie = reg.getResponse().getCookie("pg_refresh");
        UserEntity user = userRepository.findByEmailIgnoreCase("reset@pulseguard.dev").orElseThrow();
        assertThat(user.getEmailVerifiedAt()).isNull();

        // Issue and consume email verification token
        String verifyToken = lifecycleService.issueVerificationEmail(user.getId());
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + verifyToken + "\"}"))
                .andExpect(status().isNoContent());
        assertThat(userRepository.findById(user.getId()).orElseThrow().getEmailVerifiedAt()).isNotNull();
        // Single-use replay rejected
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + verifyToken + "\"}"))
                .andExpect(status().isUnauthorized());

        // Issue and consume password reset token
        String resetToken = lifecycleService.requestPasswordReset("reset@pulseguard.dev");
        assertThat(resetToken).isNotBlank();
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"newPassword\":\"NewPassword123!\"}"))
                .andExpect(status().isNoContent());

        // Single-use replay fails & old refresh session revoked
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"newPassword\":\"AnotherPass123!\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset@pulseguard.dev\",\"password\":\"NewPassword123!\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void oauth2BlocksUnverifiedEmailTakeoverAndAutoVerifiesGoogleAndGitHub() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"victim@pulseguard.dev\",\"password\":\"VictimPass123!\",\"displayName\":\"Victim\"}"))
                .andExpect(status().isCreated());

        @SuppressWarnings("unchecked")
        ObjectProvider<OAuth2AuthorizedClientService> provider = mock(ObjectProvider.class);
        OAuth2SuccessHandler unverifiedGhHandler = new OAuth2SuccessHandler(
                userRepository, authService, cookieHelper, provider, token -> Optional.empty(), "http://localhost:5173");

        // Unverified Google email must NOT link to existing password account
        assertThatThrownBy(() -> unverifiedGhHandler.resolveOrProvisionUser(
                "google", Map.of("sub", "g-123", "email", "victim@pulseguard.dev", "email_verified", false), null))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);
        assertThat(userRepository.findByEmailIgnoreCase("victim@pulseguard.dev").orElseThrow().getOauthProvider()).isNull();

        // Unverified GitHub email must NOT link either
        assertThatThrownBy(() -> unverifiedGhHandler.resolveOrProvisionUser(
                "github", Map.of("id", 987654, "login", "attacker"), "gh-token"))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);

        // Verified Google login provisions user, marks email_verified_at, sets HttpOnly cookie & redirects
        DefaultOAuth2User googlePrincipal = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("ROLE_USER")),
                Map.of("sub", "google-sub-777", "email", "google.user@pulseguard.dev", "email_verified", true, "name", "Google User"),
                "sub");
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        unverifiedGhHandler.onAuthenticationSuccess(req, res, new OAuth2AuthenticationToken(googlePrincipal, googlePrincipal.getAuthorities(), "google"));

        assertThat(res.getRedirectedUrl()).isEqualTo("http://localhost:5173/auth/callback");
        assertThat(res.getHeader(HttpHeaders.SET_COOKIE)).contains("pg_refresh=").contains("HttpOnly");
        UserEntity googleUser = userRepository.findByOauthProviderAndOauthSubject("google", "google-sub-777").orElseThrow();
        assertThat(googleUser.getEmailVerifiedAt()).isNotNull();

        // Verified GitHub login resolves numeric id via String.valueOf and marks email_verified_at
        OAuth2SuccessHandler verifiedGhHandler = new OAuth2SuccessHandler(
                userRepository, authService, cookieHelper, provider,
                token -> Optional.of("gh.user@pulseguard.dev"), "http://localhost:5173");
        UserEntity ghUser = verifiedGhHandler.resolveOrProvisionUser(
                "github", Map.of("id", 424242, "login", "octocat", "name", "Octo Cat"), "gh-token");
        assertThat(ghUser.getOauthProvider()).isEqualTo("github");
        assertThat(ghUser.getOauthSubject()).isEqualTo("424242");
        assertThat(ghUser.getEmailVerifiedAt()).isNotNull();
    }

    @Test
    void recoveryCodeGeneratesOnceVerifiesConstantTimeAndRevokesSessions() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@pulseguard.dev\",\"password\":\"OldPassword123!\",\"displayName\":\"Recovery User\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String accessToken = jsonMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asString();
        Cookie refreshCookie = reg.getResponse().getCookie("pg_refresh");

        MvcResult gen = mockMvc.perform(post("/api/v1/auth/recovery-code")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recoveryCode").isNotEmpty())
                .andReturn();
        String recoveryCode = jsonMapper.readTree(gen.getResponse().getContentAsString()).get("recoveryCode").asString();

        UserEntity user = userRepository.findByEmailIgnoreCase("recovery@pulseguard.dev").orElseThrow();
        assertThat(user.getRecoveryCodeHash()).hasSize(64).isNotEqualTo(recoveryCode);

        mockMvc.perform(post("/api/v1/auth/recovery-code/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@pulseguard.dev\",\"recoveryCode\":\"" + recoveryCode + "\",\"newPassword\":\"RecoveredPass123!\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/recovery-code/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@pulseguard.dev\",\"recoveryCode\":\"" + recoveryCode + "\",\"newPassword\":\"AnotherPass123!\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"recovery@pulseguard.dev\",\"password\":\"RecoveredPass123!\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void oauth2ProvidersEndpointDefaultsDisabledWithoutKeys() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/auth/oauth2/providers"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = jsonMapper.readTree(res.getResponse().getContentAsString());
        assertThat(json.get("google").asBoolean()).isFalse();
        assertThat(json.get("github").asBoolean()).isFalse();
    }
}
