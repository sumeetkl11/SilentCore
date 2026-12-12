package com.pulseguard.auth;

import com.pulseguard.auth.AuthDtos.AuthSessionDto;
import com.pulseguard.auth.AuthDtos.LoginRequest;
import com.pulseguard.auth.AuthDtos.RefreshResponseDto;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthDtos.UserDto;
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
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final int DEFAULT_MONITOR_QUOTA = 25;

    private final UserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long accessTtlSeconds;
    private final long refreshTtlDays;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${pulseguard.jwt.access-ttl-seconds:900}") long accessTtlSeconds,
            @Value("${pulseguard.jwt.refresh-ttl-days:7}") long refreshTtlDays) {
        this.userRepository = userRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlDays = refreshTtlDays;
    }

    @Transactional
    public AuthSessionDto register(RegisterRequest request) {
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
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                displayName,
                DEFAULT_MONITOR_QUOTA,
                now
        ));

        String refreshToken = issueRefreshSession(user.getId(), now);
        String accessToken = issueAccessToken(user, now);
        return new AuthSessionDto(accessToken, refreshToken, accessTtlSeconds, UserDto.from(user));
    }

    @Transactional
    public AuthSessionDto login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
        }

        Instant now = Instant.now();
        String refreshToken = issueRefreshSession(user.getId(), now);
        String accessToken = issueAccessToken(user, now);
        return new AuthSessionDto(accessToken, refreshToken, accessTtlSeconds, UserDto.from(user));
    }

    @Transactional(noRollbackFor = PulseGuardException.class)
    public RefreshResponseDto refresh(String rawRefreshToken) {
        Instant now = Instant.now();
        String tokenHash = sha256Hex(rawRefreshToken);
        RefreshSessionEntity session = refreshSessionRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid refresh token"));

        if (session.isRevoked()) {
            refreshSessionRepository.revokeAllActiveForUser(session.getUserId(), now);
            throw new PulseGuardException(
                    ErrorCode.TOKEN_REUSED,
                    "Refresh token reuse detected; all active sessions revoked");
        }
        if (session.isExpired(now)) {
            session.revoke(now);
            refreshSessionRepository.save(session);
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Refresh token expired");
        }

        session.revoke(now);
        refreshSessionRepository.save(session);

        UserEntity user = userRepository.findById(session.getUserId())
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "User account missing"));

        String nextRefreshToken = issueRefreshSession(user.getId(), now);
        String nextAccessToken = issueAccessToken(user, now);
        return new RefreshResponseDto(nextAccessToken, nextRefreshToken, accessTtlSeconds);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        String tokenHash = sha256Hex(rawRefreshToken);
        refreshSessionRepository.findByTokenHash(tokenHash).ifPresent(session -> {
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

    private String issueAccessToken(UserEntity user, Instant now) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("pulseguard")
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(accessTtlSeconds))
                .claim("email", user.getEmail())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String issueRefreshSession(UUID userId, Instant now) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String tokenHash = sha256Hex(rawToken);
        Instant expiresAt = now.plus(refreshTtlDays, ChronoUnit.DAYS);
        refreshSessionRepository.save(new RefreshSessionEntity(userId, tokenHash, expiresAt, now));
        return rawToken;
    }

    static String sha256Hex(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
