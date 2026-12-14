package com.pulseguard.auth;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class RecoveryCodeService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final UserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public RecoveryCodeService(
            UserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public String generateRecoveryCode(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        String code = buildFormattedCode();
        user.updateRecoveryCodeHash(AuthService.sha256Hex(normalizeCode(code)));
        userRepository.save(user);
        return code;
    }

    @Transactional
    public void resetPasswordWithRecoveryCode(String email, String rawRecoveryCode, String newPassword) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid recovery code or email"));
        String storedHash = user.getRecoveryCodeHash();
        String candidateHash = AuthService.sha256Hex(normalizeCode(rawRecoveryCode));
        if (storedHash == null || !MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                storedHash.getBytes(StandardCharsets.UTF_8))) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid recovery code or email");
        }
        user.updatePasswordHash(passwordEncoder.encode(newPassword));
        user.updateRecoveryCodeHash(null);
        userRepository.save(user);
        refreshSessionRepository.revokeAllActiveForUser(user.getId(), Instant.now());
    }

    private String buildFormattedCode() {
        StringBuilder sb = new StringBuilder("PG");
        for (int g = 0; g < 4; g++) {
            sb.append('-');
            for (int c = 0; c < 4; c++) {
                sb.append(ALPHABET.charAt(secureRandom.nextInt(ALPHABET.length())));
            }
        }
        return sb.toString();
    }

    static String normalizeCode(String raw) {
        if (raw == null) return "";
        return raw.trim().replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
    }
}
