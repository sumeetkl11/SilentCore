package com.pulseguard.common;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;

@Service
public class AesGcmCryptoService {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_HEADERS = 20;
    private static final TypeReference<Map<String, String>> MAP_TYPE = new TypeReference<>() {};

    private final SecretKey secretKey;
    private final JsonMapper jsonMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public AesGcmCryptoService(
            @Value("${pulseguard.crypto.headers-aes-key-base64:}") String keyBase64,
            JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
        this.secretKey = parseKey(keyBase64);
    }

    private static SecretKey parseKey(String keyBase64) {
        if (keyBase64 == null || keyBase64.isBlank()) {
            return null;
        }
        byte[] raw = Base64.getDecoder().decode(keyBase64.trim());
        if (raw.length != 32) {
            throw new IllegalArgumentException(
                    "PULSEGUARD_HEADERS_AES_KEY_BASE64 must decode to exactly 32 bytes (256 bits)");
        }
        return new SecretKeySpec(raw, "AES");
    }

    public byte[] encryptJsonMap(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        if (headers.size() > MAX_HEADERS) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.VALIDATION_FAILED,
                    "At most " + MAX_HEADERS + " custom headers are allowed");
        }
        validateHeaders(headers);
        SecretKey key = requireKey();
        try {
            byte[] plaintext = jsonMapper.writeValueAsBytes(headers);
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);

            byte[] output = new byte[IV_BYTES + ciphertext.length];
            System.arraycopy(iv, 0, output, 0, IV_BYTES);
            System.arraycopy(ciphertext, 0, output, IV_BYTES, ciphertext.length);
            return output;
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt monitor headers", ex);
        }
    }

    public Map<String, String> decryptJsonMap(byte[] blob) {
        if (blob == null || blob.length == 0) {
            return Collections.emptyMap();
        }
        if (blob.length < IV_BYTES + (TAG_BITS / 8)) {
            throw new IllegalStateException("Corrupted encrypted header payload");
        }
        SecretKey key = requireKey();
        try {
            byte[] iv = new byte[IV_BYTES];
            System.arraycopy(blob, 0, iv, 0, IV_BYTES);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plaintext = cipher.doFinal(blob, IV_BYTES, blob.length - IV_BYTES);
            return jsonMapper.readValue(plaintext, MAP_TYPE);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to decrypt or authenticate monitor headers", ex);
        }
    }

    private static void validateHeaders(Map<String, String> headers) {
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String name = entry.getKey();
            String value = entry.getValue();
            if (name == null || name.isBlank() || name.length() > 128
                    || name.indexOf('\r') >= 0 || name.indexOf('\n') >= 0 || name.indexOf(':') >= 0) {
                throw new PulseGuardException(
                        PulseGuardException.ErrorCode.VALIDATION_FAILED,
                        "Invalid custom header name");
            }
            if (value == null || value.length() > 4096
                    || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
                throw new PulseGuardException(
                        PulseGuardException.ErrorCode.VALIDATION_FAILED,
                        "Invalid custom header value for " + name.trim());
            }
        }
    }

    private SecretKey requireKey() {
        if (secretKey == null) {
            throw new IllegalStateException("PULSEGUARD_HEADERS_AES_KEY_BASE64 is not configured");
        }
        return secretKey;
    }
}
