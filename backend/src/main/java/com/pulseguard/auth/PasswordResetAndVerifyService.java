package com.pulseguard.auth;

import com.pulseguard.alert.ResendEmailClient;
import com.pulseguard.auth.AuthActionTokenEntity.Purpose;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

@Service
public class PasswordResetAndVerifyService {

    private static final Duration VERIFY_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofMinutes(30);

    private final UserRepository userRepository;
    private final AuthActionTokenRepository tokenRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final ResendEmailClient emailClient;
    private final String appBaseUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordResetAndVerifyService(
            UserRepository userRepository,
            AuthActionTokenRepository tokenRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            ResendEmailClient emailClient,
            @Value("${pulseguard.app.base-url:http://localhost:5173}") String appBaseUrl) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailClient = emailClient;
        this.appBaseUrl = normalizeBaseUrl(appBaseUrl);
    }

    @Transactional
    public String issueVerificationEmail(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        if (user.getEmailVerifiedAt() != null) {
            return null;
        }
        String rawToken = issueToken(user.getId(), Purpose.VERIFY_EMAIL, VERIFY_TTL);
        String link = appBaseUrl + "/verify-email?token=" + rawToken;
        emailClient.sendTransactionalHtml(
                user.getEmail(),
                "Verify your PulseGuard email",
                "<p>Click to verify your email address (valid 24 hours):</p><p><a href=\"" + link + "\">Verify Email</a></p>");
        return rawToken;
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        Instant now = Instant.now();
        AuthActionTokenEntity token = consumeToken(rawToken, Purpose.VERIFY_EMAIL, now);
        UserEntity user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Account missing"));
        user.markEmailVerified(now);
        userRepository.save(user);
    }

    @Transactional
    public String requestPasswordReset(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            return null;
        }
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (user == null) {
            // Generic 200 OK — never disclose account existence.
            return null;
        }
        String rawToken = issueToken(user.getId(), Purpose.RESET_PASSWORD, RESET_TTL);
        String link = appBaseUrl + "/reset-password?token=" + rawToken;
        emailClient.sendTransactionalHtml(
                user.getEmail(),
                "Reset your PulseGuard password",
                "<p>Click to reset your password (valid 30 minutes):</p><p><a href=\"" + link + "\">Reset Password</a></p>");
        return rawToken;
    }

    @Transactional
    public void confirmPasswordReset(String rawToken, String newPassword) {
        Instant now = Instant.now();
        AuthActionTokenEntity token = consumeToken(rawToken, Purpose.RESET_PASSWORD, now);
        UserEntity user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Account missing"));
        user.updatePasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        refreshSessionRepository.revokeAllActiveForUser(user.getId(), now);
    }

    private String issueToken(UUID userId, Purpose purpose, Duration ttl) {
        Instant now = Instant.now();
        tokenRepository.invalidateUnusedForUserAndPurpose(userId, purpose, now);
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokenRepository.save(new AuthActionTokenEntity(
                userId, purpose, AuthService.sha256Hex(rawToken), now.plus(ttl), now));
        return rawToken;
    }

    private AuthActionTokenEntity consumeToken(String rawToken, Purpose purpose, Instant now) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid or expired token");
        }
        String candidateHash = AuthService.sha256Hex(rawToken.trim());
        AuthActionTokenEntity token = tokenRepository.findByTokenHashAndPurpose(candidateHash, purpose)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid or expired token"));
        boolean hashMatches = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                token.getTokenHash().getBytes(StandardCharsets.UTF_8));
        if (!hashMatches || token.isUsed() || token.isExpired(now)) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid or expired token");
        }
        token.markUsed(now);
        tokenRepository.save(token);
        return token;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String trimmed = baseUrl == null ? "http://localhost:5173" : baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
