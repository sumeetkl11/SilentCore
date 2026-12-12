package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.SafeHttpProber.*;
import com.pulseguard.common.SsrfGuard;
import com.sun.net.httpserver.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;

import static org.assertj.core.api.Assertions.assertThat;

class SafeHttpProberTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private static final SsrfGuard LOCAL_TEST_GUARD = new SsrfGuard(false, 8080) {
        @Override
        public ResolvedTarget validateAndResolveAddresses(String rawUrl, boolean allowLocalChaosInDev) {
            return new ResolvedTarget(URI.create(rawUrl), List.of(InetAddress.getLoopbackAddress()));
        }
    };

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    void blocksSsrfTargetsBeforeSendingAnyHttpTraffic() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        server = startRoutes(Map.of("/health", ex -> {
            hits.incrementAndGet();
            respond(ex, 200, "application/json", "{\"ok\":true}");
        }));
        SafeHttpProber prober = new SafeHttpProber(new SsrfGuard(false, 8080), JSON_MAPPER, false);
        for (String target : List.of(url("/health"), "http://169.254.169.254/latest/meta-data",
                "http://10.0.0.5/internal", "http://[::1]:8080/health")) {
            ProbeOutcome outcome = prober.probe(getReq(target, 2000, 500, true));
            assertThat(outcome.outcome()).isEqualTo(CheckOutcome.SSRF_BLOCKED);
            assertThat(outcome.statusCode()).isNull();
            assertThat(outcome.errorCode()).isEqualTo("SSRF_BLOCKED");
        }
        assertThat(hits.get()).isZero();
    }

    @Test
    void blocksHttpRedirectsWithoutFollowingLocation() throws Exception {
        AtomicInteger redirectedHits = new AtomicInteger();
        server = startRoutes(Map.of(
                "/start", ex -> {
                    ex.getResponseHeaders().add("Location", url("/secret"));
                    ex.sendResponseHeaders(302, -1);
                    ex.close();
                },
                "/secret", ex -> {
                    redirectedHits.incrementAndGet();
                    respond(ex, 200, "text/plain", "secret");
                }));
        ProbeOutcome outcome = localProber().probe(getReq(url("/start"), 2000, 500, true));
        assertThat(outcome.outcome()).isEqualTo(CheckOutcome.HTTP_ERROR);
        assertThat(outcome.statusCode()).isEqualTo(302);
        assertThat(outcome.errorCode()).isEqualTo("REDIRECT_BLOCKED");
        assertThat(redirectedHits.get()).isZero();
    }

    @Test
    void enforcesStrictOneMegabyteBodyCap() throws Exception {
        String exactPayload = "\"" + "a".repeat(SafeHttpProber.MAX_BODY_BYTES - 2) + "\"";
        server = startRoutes(Map.of(
                "/exact", ex -> respond(ex, 200, "application/json", exactPayload),
                "/header-over", ex -> respond(ex, 200, "application/json", "a".repeat(SafeHttpProber.MAX_BODY_BYTES + 1)),
                "/chunked-over", ex -> {
                    ex.getResponseHeaders().add("Content-Type", "application/json");
                    ex.sendResponseHeaders(200, 0);
                    byte[] chunk = new byte[65_536];
                    try (OutputStream os = ex.getResponseBody()) {
                        for (int i = 0; i < 20; i++) os.write(chunk);
                    } catch (IOException ignored) { }
                }));

        SafeHttpProber prober = localProber();
        ProbeOutcome exact = prober.probe(getReq(url("/exact"), 3000, 1500, true));
        assertThat(exact.outcome()).isEqualTo(CheckOutcome.SUCCESS);
        assertThat(exact.parsedJson()).isNotNull();

        for (String path : List.of("/header-over", "/chunked-over")) {
            ProbeOutcome oversized = prober.probe(getReq(url(path), 3000, 1500, true));
            assertThat(oversized.outcome()).isEqualTo(CheckOutcome.BODY_TOO_LARGE);
            assertThat(oversized.statusCode()).isEqualTo(200);
            assertThat(oversized.errorCode()).isEqualTo("BODY_TOO_LARGE");
            assertThat(oversized.parsedJson()).isNull();
        }
    }

    @Test
    void classifiesHealthyDegradedLatencyAndNonJsonWithoutLeakingPayloads() throws Exception {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        server = startRoutes(Map.of(
                "/fast", ex -> {
                    method.set(ex.getRequestMethod());
                    auth.set(ex.getRequestHeaders().getFirst("Authorization"));
                    body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    respond(ex, 200, "application/json", "{\"secret\":\"tok_live_999\"}");
                },
                "/slow", ex -> { sleepQuietly(220); respond(ex, 200, "application/json", "{\"ok\":true}"); },
                "/html", ex -> respond(ex, 200, "text/html", "<html>Maintenance_Secret_HTML</html>"),
                "/err", ex -> respond(ex, 503, "text/plain", "secret-backend-trace")));

        SafeHttpProber prober = localProber();
        ProbeOutcome fast = prober.probe(new ProbeRequest(
                url("/fast"), "POST", "{\"ping\":1}", Map.of("Authorization", "Bearer top-secret"), 2000, 1500, true));
        assertThat(fast.outcome()).isEqualTo(CheckOutcome.SUCCESS);
        assertThat(fast.sslDaysRemaining()).isNull();
        assertThat(fast.parsedJson()).isNotNull();
        assertThat(fast.nonJsonBody()).isFalse();
        assertThat(method.get()).isEqualTo("POST");
        assertThat(auth.get()).isEqualTo("Bearer top-secret");
        assertThat(body.get()).isEqualTo("{\"ping\":1}");
        assertThat(prober.probe(getReq(url("/fast"), 2000, 1500, false)).parsedJson()).isNull();

        ProbeOutcome slow = prober.probe(getReq(url("/slow"), 2000, 100, true));
        assertThat(slow.outcome()).isEqualTo(CheckOutcome.DEGRADED_LATENCY);
        assertThat(slow.latencyMs()).isGreaterThanOrEqualTo(100);
        assertThat(slow.parsedJson()).isNotNull();

        ProbeOutcome html = prober.probe(getReq(url("/html"), 2000, 1500, true));
        assertThat(html.outcome()).isEqualTo(CheckOutcome.SUCCESS);
        assertThat(html.parsedJson()).isNull();
        assertThat(html.nonJsonBody()).isTrue();
        assertThat(html.errorCode()).isNull();

        ProbeOutcome err = prober.probe(getReq(url("/err"), 2000, 1500, true));
        assertThat(err.outcome()).isEqualTo(CheckOutcome.HTTP_ERROR);
        assertThat(err.statusCode()).isEqualTo(503);
        assertThat(err.errorCode()).isEqualTo("HTTP_503");
    }

    @Test
    void enforcesClampedReadTimeoutOnSlowHeadersAndStalledBodies() throws Exception {
        server = startRoutes(Map.of(
                "/hang", ex -> { sleepQuietly(800); respond(ex, 200, "application/json", "{}"); },
                "/stalled-body", ex -> { ex.sendResponseHeaders(200, 100); sleepQuietly(800); }));
        for (String path : List.of("/hang", "/stalled-body")) {
            ProbeOutcome outcome = localProber().probe(getReq(url(path), 500, 200, true));
            assertThat(outcome.outcome()).isEqualTo(CheckOutcome.TIMEOUT);
            assertThat(outcome.errorCode()).isEqualTo("TIMEOUT");
        }
    }

    @Test
    void capturesX509SslDaysRemainingFromHttpsSession(@TempDir Path tempDir) throws Exception {
        SSLContext sslContext = buildTestSslContext(tempDir, 30);
        HttpsServer https = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        https.setHttpsConfigurator(new HttpsConfigurator(sslContext));
        https.createContext("/tls", ex -> respond(ex, 200, "application/json", "{\"tls\":true}"));
        https.start();
        server = https;

        SafeHttpProber prober = new SafeHttpProber(
                LOCAL_TEST_GUARD, JSON_MAPPER, false, sslContext, Clock.fixed(Instant.now(), ZoneOffset.UTC));
        ProbeOutcome outcome = prober.probe(getReq("https://127.0.0.1:" + server.getAddress().getPort() + "/tls", 3000, 1500, true));
        assertThat(outcome.outcome()).isEqualTo(CheckOutcome.SUCCESS);
        assertThat(outcome.sslDaysRemaining()).isNotNull().isBetween(28, 31);
        assertThat(outcome.parsedJson()).isNotNull();
    }

    private SafeHttpProber localProber() { return new SafeHttpProber(LOCAL_TEST_GUARD, JSON_MAPPER, false); }
    private static ProbeRequest getReq(String url, int tMs, int degMs, boolean ast) { return new ProbeRequest(url, "GET", null, Map.of(), tMs, degMs, ast); }
    private String url(String path) { return "http://127.0.0.1:" + server.getAddress().getPort() + path; }

    private static HttpServer startRoutes(Map<String, HttpHandler> routes) throws IOException {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        routes.forEach(http::createContext);
        http.start();
        return http;
    }

    private static void respond(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void sleepQuietly(long millis) {
        try { Thread.sleep(millis); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }

    private static SSLContext buildTestSslContext(Path tempDir, int validityDays) throws Exception {
        Path ksPath = tempDir.resolve("test-tls.p12");
        char[] pwd = "changeit".toCharArray();
        Process proc = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "keytool").toString(), "-genkeypair",
                "-alias", "pg-test", "-keyalg", "RSA", "-keysize", "2048",
                "-validity", String.valueOf(validityDays), "-storetype", "PKCS12",
                "-keystore", ksPath.toString(), "-storepass", "changeit", "-keypass", "changeit",
                "-dname", "CN=127.0.0.1", "-ext", "SAN=ip:127.0.0.1,dns:localhost")
                .redirectErrorStream(true).start();
        assertThat(proc.waitFor()).as(new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).isZero();

        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(ksPath)) {
            ks.load(in, pwd);
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, pwd);
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), tmf.getTrustManagers(), null);
        return ctx;
    }
}
