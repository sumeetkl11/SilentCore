package com.pulseguard.auth;

import com.pulseguard.auth.AuthDtos.AuthSessionDto;
import com.pulseguard.auth.AuthDtos.LoginRequest;
import com.pulseguard.auth.AuthDtos.RefreshResponseDto;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthDtos.SessionDto;
import com.pulseguard.auth.AuthDtos.UserDto;
import com.pulseguard.auth.RefreshCookieHelper.RequestMetadata;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final int DEFAULT_MONITOR_QUOTA = 25;

    public record IssuedSession(AuthSessionDto session, String rawRefreshToken) {}
    public record RotatedSession(RefreshResponseDto response, String rawRefreshToken) {}

    private final UserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long accessTtlSeconds;
    private final long refreshTtlDays;
    private final boolean requireVerifiedEmail;
    private final int defaultMonitorQuota;
    private final SecureRandom secureRandom = new SecureRandom();

    @org.springframework.beans.factory.annotation.Autowired
    public AuthService(
            UserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${pulseguard.jwt.access-ttl-seconds:900}") long accessTtlSeconds,
            @Value("${pulseguard.jwt.refresh-ttl-days:7}") long refreshTtlDays,
            @Value("${pulseguard.auth.require-verified-email:false}") boolean requireVerifiedEmail,
            @Value("${pulseguard.quotas.default-monitors:25}") int defaultMonitorQuota) {
        this.userRepository = userRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlDays = refreshTtlDays;
        this.requireVerifiedEmail = requireVerifiedEmail;
        this.defaultMonitorQuota = Math.clamp(defaultMonitorQuota, 1, 500);
    }

    public AuthService(
            UserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            long accessTtlSeconds,
            long refreshTtlDays,
            boolean requireVerifiedEmail) {
        this(userRepository, refreshSessionRepository, passwordEncoder, jwtEncoder,
                accessTtlSeconds, refreshTtlDays, requireVerifiedEmail, DEFAULT_MONITOR_QUOTA);
    }

    @Transactional
    public AuthSessionDto register(RegisterRequest request) {
        return registerWithCookie(request, RequestMetadata.EMPTY).session();
    }

    @Transactional
    public IssuedSession registerWithCookie(RegisterRequest request, RequestMetadata metadata) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new PulseGuardException(ErrorCode.CONFLICT, "An account with this email already exists");
        }
        String displayName = request.displayName().trim();
        if (displayName.length() < 2) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Display name must be at least 2 characters");
        }
        Instant now = Instant.now();
        UserEntity user = userRepository.save(new UserEntity(
                normalizedEmail, passwordEncoder.encode(request.password()), displayName, defaultMonitorQuota, now));
        String refreshToken = issueRefreshSession(user.getId(), now, metadata);
        return new IssuedSession(new AuthSessionDto(issueAccessToken(user, now), accessTtlSeconds, UserDto.from(user)), refreshToken);
    }

    @Transactional
    public AuthSessionDto login(LoginRequest request) {
        return loginWithCookie(request, RequestMetadata.EMPTY).session();
    }

    @Transactional
    public IssuedSession loginWithCookie(LoginRequest request, RequestMetadata metadata) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password"));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }
        if (requireVerifiedEmail && user.getEmailVerifiedAt() == null) {
            throw new PulseGuardException(ErrorCode.ACCESS_DENIED, "Please verify your email address before signing in");
        }
        Instant now = Instant.now();
        String refreshToken = issueRefreshSession(user.getId(), now, metadata);
        return new IssuedSession(new AuthSessionDto(issueAccessToken(user, now), accessTtlSeconds, UserDto.from(user)), refreshToken);
    }

    @Transactional(noRollbackFor = PulseGuardException.class)
    public RotatedSession refresh(String rawRefreshToken, RequestMetadata metadata) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Missing refresh token");
        }
        Instant now = Instant.now();
        RefreshSessionEntity session = refreshSessionRepository.findByTokenHash(sha256Hex(rawRefreshToken))
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid refresh token"));

        if (session.isRevoked()) {
            refreshSessionRepository.revokeAllActiveForUser(session.getUserId(), now);
            throw new PulseGuardException(ErrorCode.TOKEN_REUSED, "Refresh token reuse detected; all active sessions revoked");
        }
        if (session.isExpired(now)) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Refresh token expired");
        }

        session.revoke(now);
        refreshSessionRepository.save(session);
        UserEntity user = userRepository.findById(session.getUserId())
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "User account missing"));

        String nextRefreshToken = issueRefreshSession(user.getId(), now, metadata);
        return new RotatedSession(new RefreshResponseDto(issueAccessToken(user, now), accessTtlSeconds), nextRefreshToken);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        refreshSessionRepository.findByTokenHash(sha256Hex(rawRefreshToken)).ifPresent(session -> {
            if (!session.isRevoked()) {
                session.revoke(Instant.now());
                refreshSessionRepository.save(session);
            }
        });
    }

    @Transactional(readOnly = true)
    public UserDto currentUser(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        return UserDto.from(user);
    }

    @Transactional(readOnly = true)
    public List<SessionDto> listActiveSessions(UUID userId, String currentRawRefreshToken) {
        String currentHash = (currentRawRefreshToken == null || currentRawRefreshToken.isBlank())
                ? null : sha256Hex(currentRawRefreshToken);
        return refreshSessionRepository
                .findAllByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(userId, Instant.now())
                .stream()
                .map(s -> new SessionDto(s.getId(), s.getUserAgent(), s.getIpSummary(),
                        s.getCreatedAt(), s.getLastUsedAt(), s.getExpiresAt(),
                        currentHash != null && currentHash.equals(s.getTokenHash())))
                .toList();
    }

    @Transactional
    public boolean revokeSession(UUID userId, UUID sessionId, String currentRawRefreshToken) {
        RefreshSessionEntity session = refreshSessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Session not found"));
        if (!session.isRevoked()) {
            session.revoke(Instant.now());
            refreshSessionRepository.save(session);
        }
        return currentRawRefreshToken != null && !currentRawRefreshToken.isBlank()
                && sha256Hex(currentRawRefreshToken).equals(session.getTokenHash());
    }

    @Transactional
    public void revokeAllSessions(UUID userId) {
        refreshSessionRepository.revokeAllActiveForUser(userId, Instant.now());
    }

    @Transactional
    public void deleteAccount(UUID userId, String currentPassword, String confirmEmail) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        if (user.getPasswordHash() != null) {
            if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Current password is incorrect");
            }
        } else if (confirmEmail == null || !confirmEmail.trim().equalsIgnoreCase(user.getEmail())) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Enter your account email to confirm deletion");
        }
        refreshSessionRepository.revokeAllActiveForUser(userId, Instant.now());
        userRepository.delete(user);
    }

    @Transactional
    public String issueRefreshSessionForUser(UUID userId, RequestMetadata metadata) {
        return issueRefreshSession(userId, Instant.now(), metadata == null ? RequestMetadata.EMPTY : metadata);
    }

    private String issueAccessToken(UserEntity user, Instant now) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("pulseguard").subject(user.getId().toString())
                .issuedAt(now).expiresAt(now.plusSeconds(accessTtlSeconds))
                .claim("email", user.getEmail()).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String issueRefreshSession(UUID userId, Instant now, RequestMetadata metadata) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = now.plus(refreshTtlDays, ChronoUnit.DAYS);
        refreshSessionRepository.save(new RefreshSessionEntity(
                userId, sha256Hex(rawToken), expiresAt, now, metadata.userAgent(), metadata.ipSummary()));
        return rawToken;
    }

    static String sha256Hex(String token) {
        try {
            byte[] hashed = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
