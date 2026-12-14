package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.TlsCertExtractor.TlsInfo;
import com.pulseguard.common.PinnedHttpClientFactory;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.SsrfGuard;
import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.HttpHostConnectException;
import org.apache.hc.client5.http.classic.methods.*;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.http.*;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class SafeHttpProber implements AutoCloseable {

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
            String errorCode, JsonNode parsedJson, boolean nonJsonBody, Instant checkedAt,
            String sslIssuer, Instant sslExpiresAt) {
        public ProbeOutcome(CheckOutcome outcome, Integer statusCode, int latencyMs, Integer sslDaysRemaining,
                String errorCode, JsonNode parsedJson, boolean nonJsonBody, Instant checkedAt) {
            this(outcome, statusCode, latencyMs, sslDaysRemaining, errorCode, parsedJson, nonJsonBody, checkedAt, null, null);
        }
    }

    private final SsrfGuard ssrfGuard;
    private final JsonMapper jsonMapper;
    private final boolean allowLocalChaosInDev;
    private final Clock clock;
    private final CloseableHttpClient httpClient;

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
        this.clock = Objects.requireNonNull(clock, "clock is required");
        this.httpClient = PinnedHttpClientFactory.buildClient(sslContext, 64, 16, MAX_CONNECT_TIMEOUT_MS, MAX_TIMEOUT_MS);
    }

    public ProbeOutcome probe(ProbeRequest request) {
        Objects.requireNonNull(request, "request is required");
        SsrfGuard.ResolvedTarget resolved;
        try {
            resolved = ssrfGuard.validateAndResolveAddresses(request.targetUrl(), allowLocalChaosInDev);
        } catch (PulseGuardException ex) {
            return failure(CheckOutcome.SSRF_BLOCKED, null, 0, TlsInfo.EMPTY, "SSRF_BLOCKED");
        }
        if (resolved.addresses().isEmpty()) {
            return failure(CheckOutcome.SSRF_BLOCKED, null, 0, TlsInfo.EMPTY, "SSRF_BLOCKED");
        }
        return executeProbe(resolved, request, Math.clamp(request.timeoutMs(), MIN_TIMEOUT_MS, MAX_TIMEOUT_MS));
    }

    private ProbeOutcome executeProbe(SsrfGuard.ResolvedTarget resolved, ProbeRequest request, int readTimeoutMs) {
        long startNanos = System.nanoTime();
        AtomicBoolean bodyTimedOut = new AtomicBoolean(false);
        HttpUriRequestBase httpReq = buildHttpRequest(resolved, request, readTimeoutMs);
        HttpClientContext context = HttpClientContext.create();
        Integer[] statusHolder = new Integer[1];
        TlsInfo[] tlsHolder = {TlsInfo.EMPTY};
        try {
            return PinnedHttpClientFactory.withPinnedTargetIo(resolved, () -> httpClient.execute(httpReq, context,
                    res -> handleResponse(httpReq, context, res, request, readTimeoutMs, startNanos, bodyTimedOut, statusHolder, tlsHolder)));
        } catch (SocketTimeoutException ex) {
            return failure(CheckOutcome.TIMEOUT, statusHolder[0], elapsedMs(startNanos), tlsHolder[0], "TIMEOUT");
        } catch (IOException ex) {
            if (bodyTimedOut.get()) return failure(CheckOutcome.TIMEOUT, statusHolder[0], elapsedMs(startNanos), tlsHolder[0], "TIMEOUT");
            String code = ex instanceof SSLException ? "TLS_ERROR"
                    : (ex instanceof ConnectException || ex instanceof HttpHostConnectException ? "CONNECT_FAILED" : "NETWORK_ERROR");
            return failure(CheckOutcome.NETWORK_ERROR, statusHolder[0], elapsedMs(startNanos), tlsHolder[0], code);
        }
    }

    private ProbeOutcome handleResponse(
            HttpUriRequestBase httpReq, HttpClientContext context, ClassicHttpResponse response, ProbeRequest request,
            int readTimeoutMs, long startNanos, AtomicBoolean bodyTimedOut, Integer[] statusHolder, TlsInfo[] tlsHolder) throws IOException {
        int status = response.getCode();
        statusHolder[0] = status;
        TlsInfo tls = TlsCertExtractor.extract(context.getSSLSession(), clock);
        tlsHolder[0] = tls;
        if (contentLengthExceedsCap(response)) {
            abort(httpReq, null);
            return failure(CheckOutcome.BODY_TOO_LARGE, status, elapsedMs(startNanos), tls, "BODY_TOO_LARGE");
        }
        HttpEntity entity = response.getEntity();
        InputStream in = entity == null ? InputStream.nullInputStream() : entity.getContent();
        byte[] bodyBytes = readCappedBody(httpReq, in, is2xx(status) && request.captureSchemaAst(),
                readTimeoutMs - elapsedMs(startNanos), bodyTimedOut);
        if (bodyTimedOut.get()) return failure(CheckOutcome.TIMEOUT, status, elapsedMs(startNanos), tls, "TIMEOUT");
        return bodyBytes == null
                ? failure(CheckOutcome.BODY_TOO_LARGE, status, elapsedMs(startNanos), tls, "BODY_TOO_LARGE")
                : buildOutcome(status, elapsedMs(startNanos), tls, bodyBytes, request);
    }

    private ProbeOutcome buildOutcome(int status, int latencyMs, TlsInfo tls, byte[] bodyBytes, ProbeRequest request) {
        if (status >= 300 && status < 400) {
            return failure(CheckOutcome.HTTP_ERROR, status, latencyMs, tls, status == 304 ? "HTTP_304" : "REDIRECT_BLOCKED");
        }
        if (!is2xx(status)) return failure(CheckOutcome.HTTP_ERROR, status, latencyMs, tls, "HTTP_" + status);
        JsonNode parsedJson = request.captureSchemaAst() ? parseJsonOrNull(bodyBytes) : null;
        boolean nonJson = request.captureSchemaAst() && parsedJson == null;
        boolean slow = latencyMs >= request.degradedLatencyMs();
        return new ProbeOutcome(slow ? CheckOutcome.DEGRADED_LATENCY : CheckOutcome.SUCCESS, status, latencyMs,
                tls.daysRemaining(), slow ? "DEGRADED_LATENCY" : null, parsedJson, nonJson, clock.instant(),
                tls.issuer(), tls.expiresAt());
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
            HttpUriRequestBase httpReq, InputStream in, boolean buffer, long remainingMs, AtomicBoolean timedOut) throws IOException {
        if (remainingMs <= 0) { timedOut.set(true); abort(httpReq, in); return null; }
        ScheduledFuture<?> deadline = TIMEOUT_SCHEDULER.schedule(() -> {
            timedOut.set(true);
            abort(httpReq, in);
        }, remainingMs, TimeUnit.MILLISECONDS);
        try (in) {
            ByteArrayOutputStream out = buffer ? new ByteArrayOutputStream() : null;
            byte[] chunk = new byte[STREAM_CHUNK_BYTES];
            for (int total = 0, n; (n = in.read(chunk)) != -1; ) {
                if ((total += n) > MAX_BODY_BYTES) { abort(httpReq, in); return null; }
                if (out != null) out.write(chunk, 0, n);
            }
            return out != null ? out.toByteArray() : new byte[0];
        } finally {
            deadline.cancel(false);
        }
    }

    private static HttpUriRequestBase buildHttpRequest(SsrfGuard.ResolvedTarget resolved, ProbeRequest req, int readTimeoutMs) {
        HttpUriRequestBase httpReq = "POST".equals(req.httpMethod()) ? new HttpPost(resolved.uri()) : new HttpGet(resolved.uri());
        if (httpReq instanceof HttpPost post) {
            post.setEntity(new StringEntity(req.requestBody() == null ? "" : req.requestBody(), StandardCharsets.UTF_8));
        }
        int connectMs = Math.min(MAX_CONNECT_TIMEOUT_MS, readTimeoutMs);
        httpReq.setConfig(RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofMilliseconds(connectMs))
                .setResponseTimeout(Timeout.ofMilliseconds(readTimeoutMs))
                .setRedirectsEnabled(false).build());
        req.headers().forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !RESTRICTED_HEADERS.contains(k.trim().toLowerCase(Locale.ROOT))) {
                httpReq.addHeader(k.trim(), v);
            }
        });
        return httpReq;
    }

    private ProbeOutcome failure(CheckOutcome outcome, Integer status, int latencyMs, TlsInfo tls, String errorCode) {
        TlsInfo safeTls = tls == null ? TlsInfo.EMPTY : tls;
        return new ProbeOutcome(outcome, status, latencyMs, safeTls.daysRemaining(), errorCode, null, false, clock.instant(),
                safeTls.issuer(), safeTls.expiresAt());
    }

    private static boolean contentLengthExceedsCap(ClassicHttpResponse response) {
        Header h = response.getFirstHeader("Content-Length");
        if (h == null || h.getValue() == null) return false;
        try { return Long.parseLong(h.getValue().trim()) > MAX_BODY_BYTES; } catch (NumberFormatException ex) { return false; }
    }

    private static void abort(HttpUriRequestBase httpReq, InputStream in) {
        httpReq.cancel();
        if (in != null) { try { in.close(); } catch (IOException ignored) {} }
    }

    private static int elapsedMs(long startNanos) {
        return (int) Math.clamp(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos), 0L, 15_000L);
    }

    private static boolean is2xx(int statusCode) { return statusCode >= 200 && statusCode < 300; }

    @PreDestroy
    @Override
    public void close() { try { httpClient.close(); } catch (IOException ignored) {} }
}
