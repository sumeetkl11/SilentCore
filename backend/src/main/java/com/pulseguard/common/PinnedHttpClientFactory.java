package com.pulseguard.common;

import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Builds pooled Apache HttpClient 5 instances whose DnsResolver is fail-closed and serves ONLY
 * SsrfGuard-validated InetAddresses bound for the current request, closing DNS rebinding TOCTOU gaps
 * while preserving HTTP Host headers, HTTPS TLS SNI, and X.509 hostname verification.
 */
public final class PinnedHttpClientFactory {

    @FunctionalInterface
    public interface IoSupplier<T> {
        T get() throws IOException;
    }

    private static final ThreadLocal<Map<String, InetAddress[]>> PINNED_HOSTS = new ThreadLocal<>();

    private static final DnsResolver PINNED_RESOLVER = new DnsResolver() {
        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            return resolvePinned(host);
        }

        @Override
        public String resolveCanonicalHostname(String host) throws UnknownHostException {
            resolvePinned(host);
            return host;
        }
    };

    private PinnedHttpClientFactory() {
    }

    public static CloseableHttpClient buildClient(
            SSLContext customSslContext,
            int maxConnTotal,
            int maxConnPerRoute,
            int connectTimeoutMs,
            int socketTimeoutMs) {
        ConnectionConfig connConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofMilliseconds(connectTimeoutMs))
                .setSocketTimeout(Timeout.ofMilliseconds(socketTimeoutMs))
                .setTimeToLive(TimeValue.ofSeconds(30))
                .build();

        PoolingHttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(PINNED_RESOLVER)
                .setMaxConnTotal(maxConnTotal)
                .setMaxConnPerRoute(maxConnPerRoute)
                .setDefaultConnectionConfig(connConfig)
                .setTlsSocketStrategy(customSslContext != null
                        ? new DefaultClientTlsStrategy(customSslContext)
                        : DefaultClientTlsStrategy.createDefault())
                .build();

        return HttpClients.custom()
                .setConnectionManager(cm)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .evictExpiredConnections()
                .evictIdleConnections(TimeValue.ofSeconds(30))
                .build();
    }

    public static <T> T withPinnedTargetIo(SsrfGuard.ResolvedTarget target, IoSupplier<T> action) throws IOException {
        Map<String, InetAddress[]> previous = PINNED_HOSTS.get();
        PINNED_HOSTS.set(Map.of(normalizeHost(target.uri().getHost()), toArray(target.addresses())));
        try {
            return action.get();
        } finally {
            restore(previous);
        }
    }

    public static <T> T withPinnedTarget(SsrfGuard.ResolvedTarget target, Supplier<T> action) {
        Map<String, InetAddress[]> previous = PINNED_HOSTS.get();
        PINNED_HOSTS.set(Map.of(normalizeHost(target.uri().getHost()), toArray(target.addresses())));
        try {
            return action.get();
        } finally {
            restore(previous);
        }
    }

    static InetAddress[] resolvePinned(String host) throws UnknownHostException {
        Map<String, InetAddress[]> pinned = PINNED_HOSTS.get();
        String key = normalizeHost(host);
        InetAddress[] addresses = pinned == null ? null : pinned.get(key);
        if (addresses == null || addresses.length == 0) {
            throw new UnknownHostException("Unvalidated host rejected by SSRF DNS pinning: " + host);
        }
        return addresses;
    }

    private static InetAddress[] toArray(List<InetAddress> addresses) {
        return addresses == null ? new InetAddress[0] : addresses.toArray(InetAddress[]::new);
    }

    private static String normalizeHost(String host) {
        if (host == null) return "";
        String trimmed = host.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length() > 2) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static void restore(Map<String, InetAddress[]> previous) {
        if (previous == null) {
            PINNED_HOSTS.remove();
        } else {
            PINNED_HOSTS.set(previous);
        }
    }
}
