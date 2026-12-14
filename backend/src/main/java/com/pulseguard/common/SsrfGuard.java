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
import java.util.regex.Pattern;

@Component
public class SsrfGuard {

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    public record ResolvedTarget(URI uri, List<InetAddress> addresses) {
    }

    private static final int MIN_URL_LENGTH = 10;
    private static final int MAX_URL_LENGTH = 2048;
    private static final Pattern CHAOS_TARGET_PATH_PATTERN = Pattern.compile(
            "\\A/api/v1/chaos/target(/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})?\\z");

    private final DnsResolver dnsResolver;
    private final boolean defaultAllowLocalChaosInDev;
    private final int localChaosPort;

    @Autowired
    public SsrfGuard(
            @Value("${pulseguard.ssrf.allow-local-chaos-in-dev:false}") boolean defaultAllowLocalChaosInDev,
            @Value("${pulseguard.ssrf.local-chaos-port:${server.port:8080}}") int localChaosPort) {
        this(InetAddress::getAllByName, defaultAllowLocalChaosInDev, localChaosPort);
    }

    SsrfGuard(DnsResolver dnsResolver, boolean defaultAllowLocalChaosInDev) {
        this(dnsResolver, defaultAllowLocalChaosInDev, 8080);
    }

    SsrfGuard(DnsResolver dnsResolver, boolean defaultAllowLocalChaosInDev, int localChaosPort) {
        this.dnsResolver = dnsResolver;
        this.defaultAllowLocalChaosInDev = defaultAllowLocalChaosInDev;
        this.localChaosPort = localChaosPort;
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

        boolean localChaosAllowed = isPermittedLocalChaosTarget(uri, host, resolved, allowLocalChaosInDev);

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

    private boolean isPermittedLocalChaosTarget(
            URI uri,
            String host,
            InetAddress[] resolved,
            boolean allowLocalChaosInDev) {
        if (!allowLocalChaosInDev) {
            return false;
        }
        boolean localHostName = "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host);
        String rawPath = uri.getRawPath();
        if (!localHostName || rawPath == null || rawPath.contains("..")
                || !CHAOS_TARGET_PATH_PATTERN.matcher(rawPath).matches()) {
            return false;
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return false;
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        int port = uri.getPort() == -1 ? ("https".equals(scheme) ? 443 : 80) : uri.getPort();
        return port == localChaosPort
                && Arrays.stream(resolved).allMatch(InetAddress::isLoopbackAddress);
    }

    private static URI parseAndValidateUri(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new PulseGuardException(PulseGuardException.ErrorCode.SSRF_BLOCKED, "Target URL is required");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() < MIN_URL_LENGTH || trimmed.length() > MAX_URL_LENGTH) {
            throw new PulseGuardException(
                    PulseGuardException.ErrorCode.SSRF_BLOCKED,
                    "Target URL length must be between 10 and 2048 characters");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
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
        if ((b0 & 0xFE) == 0xFC || (b0 == 0xFE && (b1 & 0xC0) == 0x80) || b0 == 0xFF) {
            return true; // fc00::/7 ULA, fe80::/10 link-local, ff00::/8 multicast
        }
        if (b0 == 0x01 && b1 == 0x00 && hasZeroPrefix(b, 2, 8)) {
            return true; // 100::/64 discard-only
        }
        if (b0 == 0x20 && b1 == 0x01 && b[2] == 0x00 && b[3] == 0x00) {
            return true; // 2001::/32 Teredo
        }
        if (b0 == 0x20 && b1 == 0x02) {
            return isBlockedIpv4(new byte[]{b[2], b[3], b[4], b[5]}); // 2002::/16 6to4
        }
        if (b0 == 0x00 && b1 == 0x64 && (b[2] & 0xFF) == 0xFF && (b[3] & 0xFF) == 0x9B) {
            if ((b[4] == 0x00 && b[5] == 0x01) || hasZeroPrefix(b, 4, 12)) {
                return b[5] == 0x01 || isBlockedIpv4(new byte[]{b[12], b[13], b[14], b[15]});
            }
        }
        if (hasZeroPrefix(b, 0, 8) && (b[8] & 0xFF) == 0xFF && (b[9] & 0xFF) == 0xFF
                && b[10] == 0x00 && b[11] == 0x00) {
            return isBlockedIpv4(new byte[]{b[12], b[13], b[14], b[15]}); // ::ffff:0:0:0/96
        }
        if (hasZeroPrefix(b, 0, 10) && ((b[10] == (byte) 0xFF && b[11] == (byte) 0xFF)
                || (b[10] == 0 && b[11] == 0))) {
            return isBlockedIpv4(new byte[]{b[12], b[13], b[14], b[15]});
        }
        return false;
    }

    private static boolean hasZeroPrefix(byte[] b, int startInclusive, int endExclusive) {
        for (int i = startInclusive; i < endExclusive; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return true;
    }
}
