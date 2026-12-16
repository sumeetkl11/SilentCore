package com.pulseguard.ai;

import com.pulseguard.ai.MultiProviderLlmClient.Provider;
import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.common.AesGcmCryptoService;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserApiKeyService {

    private static final Logger log = LoggerFactory.getLogger(UserApiKeyService.class);
    private static final String KEY_MAP_ENTRY = "k";
    private static final String PROVIDER_MAP_ENTRY = "p";
    private static final String MODEL_MAP_ENTRY = "m";
    private static final int MIN_KEY_LEN = 16;
    private static final int MAX_KEY_LEN = 256;
    private static final int MAX_MODEL_LEN = 120;

    public record ApiKeyStatusDto(boolean configured, String maskedKey, String provider, String model) {
        public ApiKeyStatusDto(boolean configured, String maskedKey) {
            this(configured, maskedKey, null, null);
        }
    }

    public record DecryptedByokConfig(String apiKey, Provider provider, String model) {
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
        if (!configured) {
            return new ApiKeyStatusDto(false, null, null, null);
        }
        Optional<DecryptedByokConfig> cfg = resolveDecryptedConfig(user);
        return new ApiKeyStatusDto(
                true,
                user.getGeminiKeyMask(),
                cfg.map(c -> c.provider().name()).orElse(null),
                cfg.map(DecryptedByokConfig::model).orElse(null));
    }

    @Transactional
    public ApiKeyStatusDto saveKey(UUID userId, String rawApiKey) {
        return saveKey(userId, rawApiKey, null, null);
    }

    @Transactional
    public ApiKeyStatusDto saveKey(UUID userId, String rawApiKey, String explicitProvider, String selectedModel) {
        UserEntity user = loadUser(userId);
        String trimmed;
        if (rawApiKey != null && !rawApiKey.isBlank()) {
            trimmed = validateKey(rawApiKey);
        } else {
            trimmed = resolveDecryptedConfig(user)
                    .map(DecryptedByokConfig::apiKey)
                    .orElseThrow(() -> new PulseGuardException(
                            ErrorCode.VALIDATION_FAILED, "API key is required"));
        }
        Provider provider = MultiProviderLlmClient.resolveProvider(explicitProvider, trimmed);
        String model = sanitizeModel(selectedModel, provider);
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put(KEY_MAP_ENTRY, trimmed);
        payload.put(PROVIDER_MAP_ENTRY, provider.name());
        payload.put(MODEL_MAP_ENTRY, model);
        byte[] encrypted = cryptoService.encryptJsonMap(payload);
        String mask = maskKey(trimmed);
        user.updateGeminiApiKey(encrypted, mask);
        userRepository.save(user);
        return new ApiKeyStatusDto(true, mask, provider.name(), model);
    }

    @Transactional
    public void deleteKey(UUID userId) {
        UserEntity user = loadUser(userId);
        user.clearGeminiApiKey();
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public Optional<String> resolveDecryptedKey(UUID userId) {
        return resolveDecryptedConfig(userId).map(DecryptedByokConfig::apiKey);
    }

    @Transactional(readOnly = true)
    public Optional<DecryptedByokConfig> resolveDecryptedConfig(UUID userId) {
        return resolveDecryptedConfig(loadUser(userId));
    }

    private Optional<DecryptedByokConfig> resolveDecryptedConfig(UserEntity user) {
        byte[] encrypted = user.getEncryptedGeminiApiKey();
        if (encrypted == null || encrypted.length == 0) {
            return Optional.empty();
        }
        try {
            Map<String, String> decrypted = cryptoService.decryptJsonMap(encrypted);
            String key = decrypted.get(KEY_MAP_ENTRY);
            if (key == null || key.isBlank()) {
                return Optional.empty();
            }
            String trimmed = key.trim();
            Provider provider = MultiProviderLlmClient.resolveProvider(decrypted.get(PROVIDER_MAP_ENTRY), trimmed);
            String model = sanitizeModel(decrypted.get(MODEL_MAP_ENTRY), provider);
            return Optional.of(new DecryptedByokConfig(trimmed, provider, model));
        } catch (RuntimeException ex) {
            log.warn("Failed to decrypt saved BYOK LLM key for user {}: {}", user.getId(), ex.getClass().getSimpleName());
            throw new PulseGuardException(
                    ErrorCode.AI_DISABLED,
                    "Saved LLM API key could not be decrypted; please re-save it in Settings");
        }
    }

    static String maskKey(String key) {
        if (key == null || key.length() < 10) {
            return "••••";
        }
        return key.substring(0, 4) + "••••" + key.substring(key.length() - 4);
    }

    private static String sanitizeModel(String rawModel, Provider provider) {
        if (rawModel == null || rawModel.isBlank()) {
            return MultiProviderLlmClient.defaultFastModel(provider);
        }
        String trimmed = rawModel.trim();
        if (trimmed.length() > MAX_MODEL_LEN || trimmed.chars().anyMatch(c -> c < 0x21 || c > 0x7E)) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Invalid model identifier");
        }
        return trimmed;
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
                    "API key must be between 16 and 256 characters");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                throw new PulseGuardException(
                        ErrorCode.VALIDATION_FAILED,
                        "API key must contain only visible ASCII characters without spaces");
            }
        }
        return trimmed;
    }
}
