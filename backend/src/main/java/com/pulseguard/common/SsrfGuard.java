package com.pulseguard.common;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Component
public class SsrfGuard {

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    public record ResolvedTarget(URI uri, List<InetAddress> addresses) {
    }

    private final DnsResolver dnsResolver;
    private final boolean defaultAllowLocalChaosInDev;

    @Autowired
    public SsrfGuard(
            @Value("${pulseguard.ssrf.allow-local-chaos-in-dev:false}") boolean defaultAllowLocalChaosInDev) {
        this(InetAddress::getAllByName, defaultAllowLocalChaosInDev);
    }

    SsrfGuard(DnsResolver dnsResolver, boolean defaultAllowLocalChaosInDev) {
        this.dnsResolver = dnsResolver;
        this.defaultAllowLocalChaosInDev = defaultAllowLocalChaosInDev;
    }

    public URI validateAndResolve(String rawUrl) {
        return validateAndResolve(rawUrl, defaultAllowLocalChaosInDev);
    }

    public URI validateAndResolve(String rawUrl, boolean allowLocalChaosInDev) {
        return validateAndResolveAddresses(rawUrl, allowLocalChaosInDev).uri();
    }

    public ResolvedTarget validateAndResolveAddresses(String rawUrl, boolean allowLocalChaosInDev) {
        URI uri = parseAndValidateUri(rawUrl);
        String host = stripBrackets(uri.getHost());
        InetAddress[] resolved;
        try {
            resolved = dnsResolver.resolve(host);
        } catch (UnknownHostException ex) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.SSRF_BLOCKED,
                    "Unable to resolve target host: " + host);
        }
        if (resolved == null || resolved.length == 0) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.SSRF_BLOCKED,
                    "No IP addresses resolved for host: " + host);
        }

        String normalizedPath = uri.normalize().getPath();
        boolean localChaosAllowed = allowLocalChaosInDev
                && normalizedPath != null
                && normalizedPath.startsWith("/api/v1/chaos/")
                && Arrays.stream(resolved).allMatch(InetAddress::isLoopbackAddress);

        if (!localChaosAllowed) {
            for (InetAddress address : resolved) {
                if (isBlockedAddress(address)) {
                    throw new PulseGuardException(
                            PulseGuardException.ErrorCode.SSRF_BLOCKED,
                            "Target host resolves to restricted network address");
                }
            }
        }
        return new ResolvedTarget(uri, List.of(resolved));
    }

    private static URI parseAndValidateUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new PulseGuardException(PulseGuardException.ErrorCode.SSRF_BLOCKED, "Target URL is required");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new PulseGuardException(PulseGuardException.ErrorCode.SSRF_BLOCKED, "Malformed target URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.SSRF_BLOCKED,
                    "Only http and https URL schemes are allowed");
        }
        if (uri.getRawUserInfo() != null || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.SSRF_BLOCKED,
                    "Target URL must contain a valid host without userinfo");
        }
        return uri;
    }

    private static String stripBrackets(String host) {
        if (host.startsWith("[") && host.endsWith("]")) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }

    static boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address || bytes.length == 4) {
            return isBlockedIpv4(bytes);
        }
        if (address instanceof Inet6Address && bytes.length == 16) {
            return isBlockedIpv6(bytes);
        }
        return true;
    }

    private static boolean isBlockedIpv4(byte[] b) {
        int b0 = b[0] & 0xFF;
        int b1 = b[1] & 0xFF;
        if (b0 == 0 || b0 == 10 || b0 == 127) {
            return true;
        }
        if (b0 == 100 && (b1 & 0xC0) == 64) {
            return true; // 100.64.0.0/10 CGNAT
        }
        if (b0 == 169 && b1 == 254) {
            return true; // 169.254.0.0/16 Link-local / cloud metadata
        }
        if (b0 == 172 && b1 >= 16 && b1 <= 31) {
            return true; // 172.16.0.0/12 RFC1918
        }
        if (b0 == 192 && b1 == 168) {
            return true; // 192.168.0.0/16 RFC1918
        }
        return b0 >= 224; // Multicast, reserved, broadcast
    }

    private static boolean isBlockedIpv6(byte[] b) {
        int b0 = b[0] & 0xFF;
        int b1 = b[1] & 0xFF;
        if ((b0 & 0xFE) == 0xFC) {
            return true; // fc00::/7 ULA
        }
        if (b0 == 0xFE && (b1 & 0xC0) == 0x80) {
            return true; // fe80::/10 Link-local
        }
        if (b0 == 0xFF) {
            return true; // ff00::/8 Multicast
        }
        boolean prefixZeros = true;
        for (int i = 0; i < 10; i++) {
            if (b[i] != 0) {
                prefixZeros = false;
                break;
            }
        }
        if (prefixZeros && ((b[10] == (byte) 0xFF && b[11] == (byte) 0xFF)
                || (b[10] == 0 && b[11] == 0))) {
            byte[] ipv4 = new byte[]{b[12], b[13], b[14], b[15]};
            return isBlockedIpv4(ipv4);
        }
        return false;
    }
}
