package com.pulseguard.ai;

import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.common.AesGcmCryptoService;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserApiKeyService {

    private static final Logger log = LoggerFactory.getLogger(UserApiKeyService.class);
    private static final String KEY_MAP_ENTRY = "k";
    private static final int MIN_KEY_LEN = 16;
    private static final int MAX_KEY_LEN = 256;

    public record ApiKeyStatusDto(boolean configured, String maskedKey) {
    }

    private final UserRepository userRepository;
    private final AesGcmCryptoService cryptoService;

    public UserApiKeyService(UserRepository userRepository, AesGcmCryptoService cryptoService) {
        this.userRepository = userRepository;
        this.cryptoService = cryptoService;
    }

    @Transactional(readOnly = true)
    public ApiKeyStatusDto getStatus(UUID userId) {
        UserEntity user = loadUser(userId);
        byte[] encrypted = user.getEncryptedGeminiApiKey();
        boolean configured = encrypted != null && encrypted.length > 0;
        return new ApiKeyStatusDto(configured, configured ? user.getGeminiKeyMask() : null);
    }

    @Transactional
    public ApiKeyStatusDto saveKey(UUID userId, String rawApiKey) {
        String trimmed = validateKey(rawApiKey);
        UserEntity user = loadUser(userId);
        byte[] encrypted = cryptoService.encryptJsonMap(Map.of(KEY_MAP_ENTRY, trimmed));
        String mask = maskKey(trimmed);
        user.updateGeminiApiKey(encrypted, mask);
        userRepository.save(user);
        return new ApiKeyStatusDto(true, mask);
    }

    @Transactional
    public void deleteKey(UUID userId) {
        UserEntity user = loadUser(userId);
        user.clearGeminiApiKey();
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public Optional<String> resolveDecryptedKey(UUID userId) {
        UserEntity user = loadUser(userId);
        byte[] encrypted = user.getEncryptedGeminiApiKey();
        if (encrypted == null || encrypted.length == 0) {
            return Optional.empty();
        }
        try {
            Map<String, String> decrypted = cryptoService.decryptJsonMap(encrypted);
            String key = decrypted.get(KEY_MAP_ENTRY);
            return (key == null || key.isBlank()) ? Optional.empty() : Optional.of(key.trim());
        } catch (RuntimeException ex) {
            log.warn("Failed to decrypt saved BYOK Gemini key for user {}: {}", userId, ex.getClass().getSimpleName());
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    "Saved Gemini API key could not be decrypted; please re-save it in Settings");
        }
    }

    static String maskKey(String key) {
        if (key == null || key.length() < 10) {
            return "••••";
        }
        return key.substring(0, 4) + "••••" + key.substring(key.length() - 4);
    }

    private UserEntity loadUser(UUID userId) {
        if (userId == null) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Authenticated user required");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
    }

    private static String validateKey(String rawApiKey) {
        String trimmed = rawApiKey == null ? "" : rawApiKey.trim();
        if (trimmed.length() < MIN_KEY_LEN || trimmed.length() > MAX_KEY_LEN) {
            throw new PulseGuardException(
                    ErrorCode.VALIDATION_FAILED,
                    "Gemini API key must be between 16 and 256 characters");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                throw new PulseGuardException(
                        ErrorCode.VALIDATION_FAILED,
                        "Gemini API key must contain only visible ASCII characters without spaces");
            }
        }
        return trimmed;
    }
}
