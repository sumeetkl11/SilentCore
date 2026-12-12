package com.pulseguard.common;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AesGcmCryptoServiceTest {

    private static final String TEST_KEY_B64 = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    private final AesGcmCryptoService crypto = new AesGcmCryptoService(TEST_KEY_B64, JsonMapper.builder().build());

    @Test
    void encryptsAndDecryptsHeadersUsingDistinctRandomIvs() {
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer super-secret-token",
                "x-api-key", "pg_live_12345"
        );

        byte[] blobA = crypto.encryptJsonMap(headers);
        byte[] blobB = crypto.encryptJsonMap(headers);

        assertThat(blobA).isNotNull();
        assertThat(blobB).isNotNull();
        assertThat(blobA).isNotEqualTo(blobB);
        assertThat(new String(blobA, StandardCharsets.UTF_8)).doesNotContain("super-secret-token");
        assertThat(crypto.decryptJsonMap(blobA)).containsExactlyInAnyOrderEntriesOf(headers);
    }

    @Test
    void rejectsTamperedCiphertextAndInvalidKeyOrHeaderLimit() {
        byte[] blob = crypto.encryptJsonMap(Map.of("x-api-key", "abc"));
        blob[blob.length - 1] ^= 0x01;

        assertThatThrownBy(() -> crypto.decryptJsonMap(blob))
                .isInstanceOf(IllegalStateException.class);

        assertThat(crypto.encryptJsonMap(Map.of())).isNull();
        assertThat(crypto.decryptJsonMap(null)).isEmpty();

        Map<String, String> tooMany = new LinkedHashMap<>();
        for (int i = 0; i < 21; i++) {
            tooMany.put("h-" + i, "v");
        }
        assertThatThrownBy(() -> crypto.encryptJsonMap(tooMany))
                .isInstanceOf(PulseGuardException.class);

        String shortKey = Base64.getEncoder().encodeToString("short".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new AesGcmCryptoService(shortKey, JsonMapper.builder().build()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> crypto.encryptJsonMap(Map.of("X-Test", "val\r\nInjected: true")))
                .isInstanceOf(PulseGuardException.class);
        assertThatThrownBy(() -> crypto.encryptJsonMap(Map.of("  ", "val")))
                .isInstanceOf(PulseGuardException.class);
    }
}
