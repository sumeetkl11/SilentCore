package com.pulseguard.common;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.SafeHttpProber;
import com.pulseguard.checker.SafeHttpProber.ProbeOutcome;
import com.pulseguard.checker.SafeHttpProber.ProbeRequest;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DnsRebindingProtectionTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    void safeHttpProberUsesPinnedIpWithoutSecondDnsLookupAndPreservesHostHeader() throws Exception {
        AtomicReference<String> receivedHost = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", ex -> {
            hits.incrementAndGet();
            receivedHost.set(ex.getRequestHeaders().getFirst("Host"));
            byte[] bytes = "{\"pinned\":true}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
        });
        server.start();
        int port = server.getAddress().getPort();

        // .invalid TLD can NEVER resolve via OS DNS; success proves HttpClient used the pinned IP only!
        String unresolvableHost = "rebind.pulseguard.invalid";
        SsrfGuard pinningGuard = new SsrfGuard(false, 8080) {
            @Override
            public ResolvedTarget validateAndResolveAddresses(String rawUrl, boolean allowLocalChaosInDev) {
                return new ResolvedTarget(URI.create(rawUrl), List.of(InetAddress.getLoopbackAddress()));
            }
        };

        try (SafeHttpProber prober = new SafeHttpProber(pinningGuard, JSON_MAPPER, false)) {
            ProbeOutcome outcome = prober.probe(new ProbeRequest(
                    "http://" + unresolvableHost + ":" + port + "/ok",
                    "GET", null, Map.of(), 2000, 1500, true));
            assertThat(outcome.outcome()).isEqualTo(CheckOutcome.SUCCESS);
            assertThat(outcome.statusCode()).isEqualTo(200);
            assertThat(hits.get()).isEqualTo(1);
            assertThat(receivedHost.get()).isEqualTo(unresolvableHost + ":" + port);

            // Second probe on the exact same shared prober verifies pooled client reuse works cleanly.
            ProbeOutcome second = prober.probe(new ProbeRequest(
                    "http://" + unresolvableHost + ":" + port + "/ok",
                    "GET", null, Map.of(), 2000, 1500, true));
            assertThat(second.outcome()).isEqualTo(CheckOutcome.SUCCESS);
            assertThat(hits.get()).isEqualTo(2);
        }
    }

    @Test
    void pinnedHttpClientFailsClosedWhenHostWasNotValidatedBySsrfGuard() throws Exception {
        try (CloseableHttpClient client = PinnedHttpClientFactory.buildClient(null, 4, 2, 1000, 1000)) {
            assertThatThrownBy(() -> client.execute(new HttpGet("http://127.0.0.1:80/should-block"), resp -> resp.getCode()))
                    .isInstanceOf(UnknownHostException.class)
                    .hasMessageContaining("Unvalidated host rejected by SSRF DNS pinning");
        }
    }
}
