package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.SsrfGuard;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.net.ssl.*;
import java.io.*;
import java.net.ConnectException;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class SafeHttpProber {

    public static final int MAX_BODY_BYTES = 1_048_576;
    public static final int MIN_TIMEOUT_MS = 500;
    public static final int MAX_TIMEOUT_MS = 10_000;
    public static final int MAX_CONNECT_TIMEOUT_MS = 5_000;

    private static final int STREAM_CHUNK_BYTES = 8_192;
    private static final Set<String> RESTRICTED_HEADERS = Set.of(
            "connection", "content-length", "expect", "host", "upgrade");
    private static final ScheduledExecutorService TIMEOUT_SCHEDULER = Executors.newSingleThreadScheduledExecutor(
            r -> Thread.ofPlatform().daemon().name("probe-body-timeout").unstarted(r));

    public record ProbeRequest(
            String targetUrl, String httpMethod, String requestBody,
            Map<String, String> headers, int timeoutMs, int degradedLatencyMs, boolean captureSchemaAst) {
        public ProbeRequest {
            httpMethod = (httpMethod == null || httpMethod.isBlank()) ? "GET" : httpMethod.trim().toUpperCase(Locale.ROOT);
            if (!"GET".equals(httpMethod) && !"POST".equals(httpMethod)) {
                throw new IllegalArgumentException("Unsupported httpMethod: " + httpMethod);
            }
            headers = headers == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        }
    }

    public record ProbeOutcome(
            CheckOutcome outcome, Integer statusCode, int latencyMs, Integer sslDaysRemaining,
            String errorCode, JsonNode parsedJson, boolean nonJsonBody, Instant checkedAt) {
    }

    private final SsrfGuard ssrfGuard;
    private final JsonMapper jsonMapper;
    private final boolean allowLocalChaosInDev;
    private final SSLContext sslContext;
    private final Clock clock;

    @Autowired
    public SafeHttpProber(
            SsrfGuard ssrfGuard, JsonMapper jsonMapper,
            @Value("${pulseguard.ssrf.allow-local-chaos-in-dev:false}") boolean allowLocalChaosInDev) {
        this(ssrfGuard, jsonMapper, allowLocalChaosInDev, null, Clock.systemUTC());
    }

    SafeHttpProber(SsrfGuard ssrfGuard, JsonMapper jsonMapper, boolean allowLocalChaosInDev, SSLContext sslContext, Clock clock) {
        this.ssrfGuard = Objects.requireNonNull(ssrfGuard, "ssrfGuard is required");
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper is required");
        this.allowLocalChaosInDev = allowLocalChaosInDev;
        this.sslContext = sslContext;
        this.clock = Objects.requireNonNull(clock, "clock is required");
    }

    public ProbeOutcome probe(ProbeRequest request) {
        Objects.requireNonNull(request, "request is required");
        SsrfGuard.ResolvedTarget resolved;
        try {
            resolved = ssrfGuard.validateAndResolveAddresses(request.targetUrl(), allowLocalChaosInDev);
        } catch (PulseGuardException ex) {
            return failure(CheckOutcome.SSRF_BLOCKED, null, 0, null, "SSRF_BLOCKED");
        }
        if (resolved.addresses().isEmpty()) {
            return failure(CheckOutcome.SSRF_BLOCKED, null, 0, null, "SSRF_BLOCKED");
        }
        int readTimeoutMs = Math.clamp(request.timeoutMs(), MIN_TIMEOUT_MS, MAX_TIMEOUT_MS);
        HttpClient.Builder builder = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(Math.min(MAX_CONNECT_TIMEOUT_MS, readTimeoutMs)));
        if (sslContext != null) {
            builder.sslContext(sslContext);
        }
        return executeProbe(builder, resolved, request, readTimeoutMs);
    }

    private ProbeOutcome executeProbe(
            HttpClient.Builder clientBuilder, SsrfGuard.ResolvedTarget resolved, ProbeRequest request, int readTimeoutMs) {
        long startNanos = System.nanoTime();
        AtomicBoolean bodyTimedOut = new AtomicBoolean(false);
        Integer status = null;
        Integer sslDays = null;
        try (HttpClient client = clientBuilder.build()) {
            HttpResponse<InputStream> response = client.send(
                    buildHttpRequest(resolved, request, readTimeoutMs), HttpResponse.BodyHandlers.ofInputStream());
            status = response.statusCode();
            sslDays = extractSslDaysRemaining(response.sslSession().orElse(null));
            if (contentLengthExceedsCap(response.headers())) {
                abort(client, response.body());
                return failure(CheckOutcome.BODY_TOO_LARGE, status, elapsedMs(startNanos), sslDays, "BODY_TOO_LARGE");
            }
            byte[] bodyBytes = readCappedBody(client, response.body(), is2xx(status) && request.captureSchemaAst(),
                    readTimeoutMs - elapsedMs(startNanos), bodyTimedOut);
            if (bodyTimedOut.get()) {
                return failure(CheckOutcome.TIMEOUT, status, elapsedMs(startNanos), sslDays, "TIMEOUT");
            }
            return bodyBytes == null
                    ? failure(CheckOutcome.BODY_TOO_LARGE, status, elapsedMs(startNanos), sslDays, "BODY_TOO_LARGE")
                    : buildOutcome(status, elapsedMs(startNanos), sslDays, bodyBytes, request);
        } catch (HttpTimeoutException ex) {
            return failure(CheckOutcome.TIMEOUT, status, elapsedMs(startNanos), sslDays, "TIMEOUT");
        } catch (IOException ex) {
            if (bodyTimedOut.get()) {
                return failure(CheckOutcome.TIMEOUT, status, elapsedMs(startNanos), sslDays, "TIMEOUT");
            }
            String code = ex instanceof SSLException ? "TLS_ERROR"
                    : (ex instanceof ConnectException ? "CONNECT_FAILED" : "NETWORK_ERROR");
            return failure(CheckOutcome.NETWORK_ERROR, status, elapsedMs(startNanos), sslDays, code);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return failure(CheckOutcome.NETWORK_ERROR, status, elapsedMs(startNanos), sslDays, "INTERRUPTED");
        }
    }

    private ProbeOutcome buildOutcome(int status, int latencyMs, Integer sslDays, byte[] bodyBytes, ProbeRequest request) {
        if (status >= 300 && status < 400) {
            return failure(CheckOutcome.HTTP_ERROR, status, latencyMs, sslDays, status == 304 ? "HTTP_304" : "REDIRECT_BLOCKED");
        }
        if (!is2xx(status)) {
            return failure(CheckOutcome.HTTP_ERROR, status, latencyMs, sslDays, "HTTP_" + status);
        }
        JsonNode parsedJson = request.captureSchemaAst() ? parseJsonOrNull(bodyBytes) : null;
        boolean nonJson = request.captureSchemaAst() && parsedJson == null;
        boolean slow = latencyMs >= request.degradedLatencyMs();
        return new ProbeOutcome(slow ? CheckOutcome.DEGRADED_LATENCY : CheckOutcome.SUCCESS, status, latencyMs,
                sslDays, slow ? "DEGRADED_LATENCY" : null, parsedJson, nonJson, clock.instant());
    }

    private JsonNode parseJsonOrNull(byte[] bodyBytes) {
        if (bodyBytes.length == 0) return null;
        try {
            JsonNode node = jsonMapper.readTree(bodyBytes);
            return (node == null || node.isMissingNode()) ? null : node;
        } catch (JacksonException ex) {
            return null;
        }
    }

    private static byte[] readCappedBody(
            HttpClient client, InputStream in, boolean buffer, long remainingMs, AtomicBoolean timedOut) throws IOException {
        if (remainingMs <= 0) {
            timedOut.set(true);
            abort(client, in);
            return null;
        }
        ScheduledFuture<?> deadline = TIMEOUT_SCHEDULER.schedule(() -> {
            timedOut.set(true);
            abort(client, in);
        }, remainingMs, TimeUnit.MILLISECONDS);
        try (in) {
            ByteArrayOutputStream out = buffer ? new ByteArrayOutputStream() : null;
            byte[] chunk = new byte[STREAM_CHUNK_BYTES];
            for (int total = 0, n; (n = in.read(chunk)) != -1; ) {
                total += n;
                if (total > MAX_BODY_BYTES) {
                    abort(client, in);
                    return null;
                }
                if (out != null) out.write(chunk, 0, n);
            }
            return out != null ? out.toByteArray() : new byte[0];
        } finally {
            deadline.cancel(false);
        }
    }

    private static HttpRequest buildHttpRequest(SsrfGuard.ResolvedTarget resolved, ProbeRequest req, int readTimeoutMs) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(resolved.uri()).timeout(Duration.ofMillis(readTimeoutMs));
        req.headers().forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !RESTRICTED_HEADERS.contains(k.trim().toLowerCase(Locale.ROOT))) {
                builder.header(k.trim(), v);
            }
        });
        return ("POST".equals(req.httpMethod())
                ? builder.POST(HttpRequest.BodyPublishers.ofString(req.requestBody() == null ? "" : req.requestBody(), StandardCharsets.UTF_8))
                : builder.GET()).build();
    }

    private Integer extractSslDaysRemaining(SSLSession session) {
        if (session == null) return null;
        try {
            Certificate[] certs = session.getPeerCertificates();
            if (certs != null && certs.length > 0 && certs[0] instanceof X509Certificate cert) {
                return (int) Math.clamp(ChronoUnit.DAYS.between(clock.instant(), cert.getNotAfter().toInstant()), -3650L, 3650L);
            }
        } catch (SSLPeerUnverifiedException ignored) {
            return null;
        }
        return null;
    }

    private ProbeOutcome failure(CheckOutcome outcome, Integer status, int latencyMs, Integer sslDays, String errorCode) {
        return new ProbeOutcome(outcome, status, latencyMs, sslDays, errorCode, null, false, clock.instant());
    }

    private static boolean contentLengthExceedsCap(HttpHeaders headers) {
        try {
            return headers.firstValueAsLong("content-length").orElse(0L) > MAX_BODY_BYTES;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static void abort(HttpClient client, InputStream in) {
        try { in.close(); } catch (IOException ignored) {}
        client.shutdownNow();
    }

    private static int elapsedMs(long startNanos) {
        return (int) Math.clamp(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos), 0L, 15_000L);
    }

    private static boolean is2xx(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }
}
