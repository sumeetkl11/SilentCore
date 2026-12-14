package com.pulseguard.auth;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves OAuth2 logins safely against account-takeover (GHSA-gc94-xqg8-v8r7 / GHSA-7g4q-wmw6-7r36)
 * by matching immutable (provider, subject) first and requiring provider-verified emails before linking.
 */
@Component
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {

    @FunctionalInterface
    interface GitHubEmailFetcher {
        Optional<String> fetchPrimaryVerifiedEmail(String accessToken);
    }

    private final UserRepository userRepository;
    private final AuthService authService;
    private final RefreshCookieHelper cookieHelper;
    private final ObjectProvider<OAuth2AuthorizedClientService> authorizedClientServiceProvider;
    private final GitHubEmailFetcher gitHubEmailFetcher;
    private final String appBaseUrl;
    private final int defaultMonitorQuota;

    @Autowired
    public OAuth2SuccessHandler(
            UserRepository userRepository,
            AuthService authService,
            RefreshCookieHelper cookieHelper,
            ObjectProvider<OAuth2AuthorizedClientService> authorizedClientServiceProvider,
            @Value("${pulseguard.app.base-url:http://localhost:5173}") String appBaseUrl,
            @Value("${pulseguard.quotas.default-monitors:25}") int defaultMonitorQuota) {
        this(userRepository, authService, cookieHelper, authorizedClientServiceProvider,
                defaultGitHubEmailFetcher(), appBaseUrl, defaultMonitorQuota);
    }

    OAuth2SuccessHandler(
            UserRepository userRepository,
            AuthService authService,
            RefreshCookieHelper cookieHelper,
            ObjectProvider<OAuth2AuthorizedClientService> authorizedClientServiceProvider,
            GitHubEmailFetcher gitHubEmailFetcher,
            String appBaseUrl) {
        this(userRepository, authService, cookieHelper, authorizedClientServiceProvider,
                gitHubEmailFetcher, appBaseUrl, 25);
    }

    OAuth2SuccessHandler(
            UserRepository userRepository,
            AuthService authService,
            RefreshCookieHelper cookieHelper,
            ObjectProvider<OAuth2AuthorizedClientService> authorizedClientServiceProvider,
            GitHubEmailFetcher gitHubEmailFetcher,
            String appBaseUrl,
            int defaultMonitorQuota) {
        this.userRepository = userRepository;
        this.authService = authService;
        this.cookieHelper = cookieHelper;
        this.authorizedClientServiceProvider = authorizedClientServiceProvider;
        this.gitHubEmailFetcher = gitHubEmailFetcher;
        this.appBaseUrl = normalizeBaseUrl(appBaseUrl);
        this.defaultMonitorQuota = Math.clamp(defaultMonitorQuota, 1, 500);
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {
        if (!(authentication instanceof OAuth2AuthenticationToken oauthToken)) {
            response.sendRedirect(appBaseUrl + "/login?oauthError=invalid_auth");
            return;
        }
        String provider = oauthToken.getAuthorizedClientRegistrationId().toLowerCase(Locale.ROOT);
        String accessToken = resolveAccessToken(oauthToken);
        try {
            UserEntity user = resolveOrProvisionUser(provider, oauthToken.getPrincipal().getAttributes(), accessToken);
            String refreshToken = authService.issueRefreshSessionForUser(
                    user.getId(), cookieHelper.extractMetadata(request));
            response.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.buildRefreshCookie(refreshToken).toString());
            response.sendRedirect(appBaseUrl + "/auth/callback");
        } catch (PulseGuardException ex) {
            response.sendRedirect(appBaseUrl + "/login?oauthError=email_unverified");
        }
    }

    @Transactional
    public UserEntity resolveOrProvisionUser(String provider, Map<String, Object> attrs, String githubAccessToken) {
        String normalizedProvider = provider == null ? "" : provider.trim().toLowerCase(Locale.ROOT);
        String subject = extractSubject(normalizedProvider, attrs);
        Instant now = Instant.now();

        Optional<UserEntity> bySubject = userRepository.findByOauthProviderAndOauthSubject(normalizedProvider, subject);
        if (bySubject.isPresent()) {
            UserEntity existing = bySubject.get();
            if (existing.getEmailVerifiedAt() == null && extractVerifiedEmail(normalizedProvider, attrs, githubAccessToken).isPresent()) {
                existing.markEmailVerified(now);
                userRepository.save(existing);
            }
            return existing;
        }

        String verifiedEmail = extractVerifiedEmail(normalizedProvider, attrs, githubAccessToken)
                .orElseThrow(() -> new PulseGuardException(
                        ErrorCode.ACCESS_DENIED, "Verified email is required to link or create an OAuth account"));

        Optional<UserEntity> byEmail = userRepository.findByEmailIgnoreCase(verifiedEmail);
        if (byEmail.isPresent()) {
            UserEntity existing = byEmail.get();
            if (existing.getOauthProvider() != null && !normalizedProvider.equals(existing.getOauthProvider())) {
                throw new PulseGuardException(ErrorCode.CONFLICT, "Email is already linked to another sign-in provider");
            }
            existing.linkOAuth(normalizedProvider, subject);
            existing.markEmailVerified(now);
            return userRepository.save(existing);
        }

        String displayName = extractDisplayName(attrs, verifiedEmail);
        UserEntity created = new UserEntity(verifiedEmail, null, displayName, defaultMonitorQuota, now);
        created.linkOAuth(normalizedProvider, subject);
        created.markEmailVerified(now);
        return userRepository.save(created);
    }

    private Optional<String> extractVerifiedEmail(String provider, Map<String, Object> attrs, String accessToken) {
        if ("google".equals(provider)) {
            Object verified = attrs.get("email_verified");
            Object email = attrs.get("email");
            if (Boolean.TRUE.equals(verified) && email instanceof String s && !s.isBlank()) {
                return Optional.of(s.trim().toLowerCase(Locale.ROOT));
            }
            return Optional.empty();
        }
        if ("github".equals(provider)) {
            if (accessToken == null || accessToken.isBlank()) {
                return Optional.empty();
            }
            return gitHubEmailFetcher.fetchPrimaryVerifiedEmail(accessToken)
                    .map(s -> s.trim().toLowerCase(Locale.ROOT));
        }
        return Optional.empty();
    }

    private static String extractSubject(String provider, Map<String, Object> attrs) {
        Object raw = "google".equals(provider) ? attrs.get("sub") : attrs.get("id");
        if (raw == null || String.valueOf(raw).isBlank()) {
            throw new PulseGuardException(ErrorCode.ACCESS_DENIED, "OAuth provider subject identifier missing");
        }
        return String.valueOf(raw).trim();
    }

    private static String extractDisplayName(Map<String, Object> attrs, String fallbackEmail) {
        for (String key : List.of("name", "login")) {
            Object v = attrs.get(key);
            if (v instanceof String s && s.trim().length() >= 2) {
                String trimmed = s.trim();
                return trimmed.length() <= 80 ? trimmed : trimmed.substring(0, 80);
            }
        }
        String prefix = fallbackEmail.split("@")[0];
        return prefix.length() >= 2 ? (prefix.length() <= 80 ? prefix : prefix.substring(0, 80)) : "PulseGuard User";
    }

    private String resolveAccessToken(OAuth2AuthenticationToken token) {
        OAuth2AuthorizedClientService svc = authorizedClientServiceProvider.getIfAvailable();
        if (svc == null) return null;
        OAuth2AuthorizedClient client = svc.loadAuthorizedClient(
                token.getAuthorizedClientRegistrationId(), token.getName());
        return (client == null || client.getAccessToken() == null) ? null : client.getAccessToken().getTokenValue();
    }

    private static GitHubEmailFetcher defaultGitHubEmailFetcher() {
        RestClient restClient = RestClient.create();
        return accessToken -> {
            try {
                List<Map<String, Object>> emails = restClient.get()
                        .uri("https://api.github.com/user/emails")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                if (emails == null) return Optional.empty();
                return emails.stream()
                        .filter(e -> Boolean.TRUE.equals(e.get("primary")) && Boolean.TRUE.equals(e.get("verified")))
                        .map(e -> e.get("email"))
                        .filter(String.class::isInstance)
                        .map(String.class::cast)
                        .filter(s -> !s.isBlank())
                        .findFirst();
            } catch (RuntimeException ex) {
                return Optional.empty();
            }
        };
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String trimmed = baseUrl == null ? "http://localhost:5173" : baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
