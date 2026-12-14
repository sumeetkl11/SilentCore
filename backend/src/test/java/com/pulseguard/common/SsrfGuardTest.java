package com.pulseguard.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.URI;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsrfGuardTest {

    private SsrfGuard guardWithDns(Map<String, InetAddress[]> records) {
        return new SsrfGuard(host -> {
            InetAddress[] found = records.get(host);
            if (found != null) {
                return found;
            }
            return InetAddress.getAllByName(host);
        }, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://127.0.0.1/health",
            "http://127.0.0.1:6379",
            "http://10.0.0.1/internal",
            "http://172.16.0.1/admin",
            "http://192.168.1.10/router",
            "http://100.64.0.1/cgnat",
            "http://169.254.169.254/latest/meta-data",
            "http://[::1]:8080/health",
            "http://[fd00::1]/ula",
            "http://[fe80::1]/link-local",
            "http://[::ffff:169.254.169.254]/latest/meta-data",
            "http://[64:ff9b::169.254.169.254]/latest/meta-data",
            "http://[2002:a9fe:a9fe::]/latest/meta-data",
            "http://[::ffff:0:169.254.169.254]/latest/meta-data",
            "http://[100::1]/discard",
            "http://a.b",
            "file:///etc/passwd",
            "ftp://example.com/file"
    })
    void rejectsBlockedIpsAndSchemes(String unsafeUrl) {
        SsrfGuard guard = guardWithDns(Map.of());

        assertThatThrownBy(() -> guard.validateAndResolve(unsafeUrl, false))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);
    }

    @Test
    void rejectsDnsRebindingToPrivateOrMetadataIp() throws Exception {
        SsrfGuard guard = guardWithDns(Map.of(
                "rebind.attacker.test",
                new InetAddress[]{
                        InetAddress.getByAddress("rebind.attacker.test", new byte[]{93, (byte) 184, (byte) 216, 34}),
                        InetAddress.getByAddress("rebind.attacker.test", new byte[]{(byte) 169, (byte) 254, (byte) 169, (byte) 254})
                },
                "ipv6map.attacker.test",
                new InetAddress[]{
                        InetAddress.getByAddress("ipv6map.attacker.test", new byte[]{
                                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 0xff, (byte) 0xff,
                                (byte) 169, (byte) 254, (byte) 169, (byte) 254
                        })
                }
        ));

        assertThatThrownBy(() -> guard.validateAndResolve("https://rebind.attacker.test/api", false))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);

        assertThatThrownBy(() -> guard.validateAndResolve("https://ipv6map.attacker.test/api", false))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);
    }

    @Test
    void allowsPublicAddressAndDevLocalChaosTargetOnly() throws Exception {
        SsrfGuard guard = guardWithDns(Map.of(
                "api.public.test",
                new InetAddress[]{InetAddress.getByAddress("api.public.test", new byte[]{93, (byte) 184, (byte) 216, 34})},
                "localhost",
                new InetAddress[]{InetAddress.getByAddress("localhost", new byte[]{127, 0, 0, 1})},
                "::1",
                new InetAddress[]{InetAddress.getByAddress("::1", new byte[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1})}
        ));

        URI publicUri = guard.validateAndResolve("https://api.public.test/v1/health", false);
        assertThat(publicUri.getHost()).isEqualTo("api.public.test");

        URI chaosUri = guard.validateAndResolve("http://localhost:8080/api/v1/chaos/target", true);
        assertThat(chaosUri.getPath()).isEqualTo("/api/v1/chaos/target");

        String validUuid = "123e4567-e89b-12d3-a456-426614174000";
        URI userChaosUri = guard.validateAndResolve(
                "http://localhost:8080/api/v1/chaos/target/" + validUuid, true);
        assertThat(userChaosUri.getPath()).isEqualTo("/api/v1/chaos/target/" + validUuid);

        URI upperUuidChaosUri = guard.validateAndResolve(
                "http://127.0.0.1:8080/api/v1/chaos/target/" + validUuid.toUpperCase(), true);
        assertThat(upperUuidChaosUri.getPath()).isEqualTo("/api/v1/chaos/target/" + validUuid.toUpperCase());

        URI ipv6ChaosUri = guard.validateAndResolve(
                "http://[::1]:8080/api/v1/chaos/target/" + validUuid, true);
        assertThat(ipv6ChaosUri.getPath()).isEqualTo("/api/v1/chaos/target/" + validUuid);

        assertThatThrownBy(() -> guard.validateAndResolve(
                "http://localhost:8080/api/v1/chaos/target/" + validUuid, false))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);

        for (String badChaosUrl : new String[]{
                "http://localhost:8080/api/v1/chaos/target/not-a-uuid",
                "http://localhost:8080/api/v1/chaos/target/g23e4567-e89b-12d3-a456-426614174000",
                "http://localhost:8080/api/v1/chaos/target/../../actuator",
                "http://localhost:8080/api/v1/chaos/target/%2e%2e/%2e%2e/actuator",
                "http://localhost:8080/api/v1/chaos/target/" + validUuid + "?x=1",
                "http://localhost:8080/api/v1/chaos/target/" + validUuid + "?",
                "http://localhost:8080/api/v1/chaos/target?x=1",
                "http://localhost:8080/api/v1/chaos/target/" + validUuid + "#frag",
                "http://localhost:8080/api/v1/chaos/target/" + validUuid + "#",
                "http://localhost:8080/api/v1/chaos/target/" + validUuid + ";jsessionid=1",
                "http://localhost:8080/api/v1/chaos/target/",
                "http://localhost:8080/api/v1/chaos/target/" + validUuid + "/extra",
                "http://localhost:8081/api/v1/chaos/target/" + validUuid
        }) {
            assertThatThrownBy(() -> guard.validateAndResolve(badChaosUrl, true))
                    .isInstanceOf(PulseGuardException.class)
                    .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                    .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);
        }

        assertThatThrownBy(() -> guard.validateAndResolve("http://127.0.0.1:6379", true))
                .isInstanceOf(PulseGuardException.class);

        assertThatThrownBy(() -> guard.validateAndResolve("http://localhost:8080/api/v1/chaos/../monitors", true))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);

        assertThatThrownBy(() -> guard.validateAndResolve("http://localhost:8080/api/v1/chaos/%2e%2e/monitors", true))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);

        assertThatThrownBy(() -> guard.validateAndResolve("http://localhost:8080/api/v1/chaos/state", true))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);

        assertThatThrownBy(() -> guard.validateAndResolve("http://127.0.0.1:6379/api/v1/chaos/target", true))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);

        String longUrl = "https://api.public.test/" + "a".repeat(2050);
        assertThatThrownBy(() -> guard.validateAndResolve(longUrl, false))
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(PulseGuardException.ErrorCode.SSRF_BLOCKED);
    }
}
