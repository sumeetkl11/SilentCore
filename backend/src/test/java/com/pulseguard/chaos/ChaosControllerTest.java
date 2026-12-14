package com.pulseguard.chaos;

import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.chaos.ChaosStateService.ChaosMode;
import com.pulseguard.monitor.MonitorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "pulseguard.chaos.latency-ms=120")
class ChaosControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private ChaosStateService chaosStateService;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;

    private String token;
    private UUID userId;
    private String tokenB;
    private UUID userBId;

    @BeforeEach
    void setUp() {
        chaosStateService.setMode(ChaosMode.HEALTHY_JSON);
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
        var sessionA = authService.register(new RegisterRequest(
                "chaos@pulseguard.dev", "StrongPassword123!", "Chaos Operator"));
        token = sessionA.accessToken();
        userId = sessionA.user().id();

        var sessionB = authService.register(new RegisterRequest(
                "chaos-b@pulseguard.dev", "StrongPassword123!", "Chaos Operator B"));
        tokenB = sessionB.accessToken();
        userBId = sessionB.user().id();
    }

    @Test
    void enforcesAuthOnStateAndPermitsPublicTarget() throws Exception {
        mockMvc.perform(get("/api/v1/chaos/state"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));

        mockMvc.perform(put("/api/v1/chaos/state")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"HTTP_500\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/chaos/target/" + userId))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.order_id").isString())
                .andExpect(jsonPath("$.data.tracking_id").isString())
                .andExpect(jsonPath("$.data.amount_cents").value(4999))
                .andExpect(jsonPath("$.data.items").isArray());

        mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.order_id").isString());

        mockMvc.perform(get("/api/v1/chaos/target/not-a-uuid"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/chaos/target/" + userId + "/extra"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readsAndUpdatesChaosStateAndValidatesMode() throws Exception {
        MvcResult initial = mockMvc.perform(get("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("HEALTHY_JSON"))
                .andExpect(jsonPath("$.targetEndpointUrl")
                        .value("http://localhost:8080/api/v1/chaos/target/" + userId))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.totalHits").value(0))
                .andExpect(jsonPath("$.lastHitAt").doesNotExist())
                .andExpect(jsonPath("$.lastStatusCode").doesNotExist())
                .andExpect(jsonPath("$.lastLatencyMs").doesNotExist())
                .andExpect(jsonPath("$.expectedJsonPreview").value(org.hamcrest.Matchers.containsString("tracking_id")))
                .andExpect(jsonPath("$.activeResponsePreview").value(org.hamcrest.Matchers.containsString("tracking_id")))
                .andReturn();

        String initialJson = initial.getResponse().getContentAsString();
        String expectedPreview = jsonMapper.readTree(initialJson).get("expectedJsonPreview").asString();
        assertThat(expectedPreview.indexOf("\"sku\"")).isLessThan(expectedPreview.indexOf("\"qty\""));

        Instant before = Instant.parse(jsonMapper.readTree(initialJson)
                .get("updatedAt").asString());

        MvcResult updated = switchMode("HTTP_500");
        Instant after = Instant.parse(jsonMapper.readTree(updated.getResponse().getContentAsString())
                .get("updatedAt").asString());
        assertThat(after).isAfterOrEqualTo(before);

        mockMvc.perform(put("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));

        mockMvc.perform(put("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"INVALID_MODE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
    }

    @Test
    void servesDeterministicPayloadsForAllSixChaosModes() throws Exception {
        String userTarget = "/api/v1/chaos/target/" + userId;
        switchMode("HTTP_500");
        mockMvc.perform(get(userTarget))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").isNotEmpty());

        switchMode("LATENCY_3S");
        long startNanos = System.nanoTime();
        mockMvc.perform(get(userTarget))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.tracking_id").isString())
                .andExpect(jsonPath("$.data.amount_cents").value(4999));
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        assertThat(elapsedMs).isGreaterThanOrEqualTo(100L);
        mockMvc.perform(get("/api/v1/chaos/state").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastLatencyMs").value(org.hamcrest.Matchers.greaterThanOrEqualTo(100)))
                .andExpect(jsonPath("$.activeResponsePreview").value(org.hamcrest.Matchers.containsString("tracking_id")));

        MvcResult missingFieldState = switchMode("SCHEMA_BREAK_MISSING_FIELD");
        String missingPreview = jsonMapper.readTree(missingFieldState.getResponse().getContentAsString())
                .get("activeResponsePreview").asString();
        assertThat(missingPreview).contains("order_id").doesNotContain("tracking_id");
        mockMvc.perform(get(userTarget))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.order_id").isString())
                .andExpect(jsonPath("$.data.tracking_id").doesNotExist())
                .andExpect(jsonPath("$.data.amount_cents").value(4999))
                .andExpect(jsonPath("$.data.items").isArray());

        MvcResult typeFlipState = switchMode("SCHEMA_BREAK_TYPE_FLIP");
        assertThat(jsonMapper.readTree(typeFlipState.getResponse().getContentAsString())
                .get("activeResponsePreview").asString()).contains("\"4999.00\"");
        MvcResult flipped = mockMvc.perform(get(userTarget))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.tracking_id").isString())
                .andReturn();
        JsonNode amountNode = jsonMapper.readTree(flipped.getResponse().getContentAsString())
                .path("data").path("amount_cents");
        assertThat(amountNode.isString()).isTrue();
        assertThat(amountNode.asString()).isEqualTo("4999.00");

        MvcResult htmlState = switchMode("NON_JSON_HTML");
        assertThat(jsonMapper.readTree(htmlState.getResponse().getContentAsString())
                .get("activeResponsePreview").asString()).contains("502 Bad Gateway");
        mockMvc.perform(get(userTarget))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<html")));
    }

    @Test
    void isolatesChaosStatePerUserAndTracksLiveTelemetryAndBoundedLru() throws Exception {
        switchMode("HTTP_500");

        mockMvc.perform(get("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("HEALTHY_JSON"))
                .andExpect(jsonPath("$.targetEndpointUrl")
                        .value("http://localhost:8080/api/v1/chaos/target/" + userBId))
                .andExpect(jsonPath("$.totalHits").value(0));

        mockMvc.perform(get("/api/v1/chaos/target/" + userId))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("CHAOS_INJECTED_HTTP_500"));

        mockMvc.perform(get("/api/v1/chaos/target/" + userBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tracking_id").isString());

        mockMvc.perform(get("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("HTTP_500"))
                .andExpect(jsonPath("$.totalHits").value(1))
                .andExpect(jsonPath("$.lastHitAt").isNotEmpty())
                .andExpect(jsonPath("$.lastStatusCode").value(500))
                .andExpect(jsonPath("$.lastLatencyMs").value(org.hamcrest.Matchers.greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.activeResponsePreview")
                        .value(org.hamcrest.Matchers.containsString("CHAOS_INJECTED_HTTP_500")));

        mockMvc.perform(get("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("HEALTHY_JSON"))
                .andExpect(jsonPath("$.totalHits").value(1))
                .andExpect(jsonPath("$.lastHitAt").isNotEmpty())
                .andExpect(jsonPath("$.lastStatusCode").value(200));

        switchModeActions("HEALTHY_JSON")
                .andExpect(jsonPath("$.totalHits").value(1))
                .andExpect(jsonPath("$.lastStatusCode").value(500))
                .andExpect(jsonPath("$.activeResponsePreview").value(org.hamcrest.Matchers.containsString("tracking_id")));

        String personalTargetUrl = "http://localhost:8080/api/v1/chaos/target/" + userId;
        mockMvc.perform(post("/api/v1/monitors")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"My Chaos Target","targetUrl":"%s","httpMethod":"GET",
                                "presetMode":"STANDARD","intervalSeconds":60,"degradedLatencyMs":1500,
                                "timeoutMs":8000,"driftDetectionEnabled":true}
                                """.formatted(personalTargetUrl)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.targetUrl").value(personalTargetUrl));

        ChaosStateService lruService = new ChaosStateService(Clock.systemUTC(), "http://localhost:8080/api/v1/chaos/target///");
        assertThat(lruService.targetEndpointUrl()).isEqualTo("http://localhost:8080/api/v1/chaos/target");
        UUID hotUser = UUID.randomUUID();
        UUID coldUser = UUID.randomUUID();
        lruService.setMode(hotUser, ChaosMode.HTTP_500);
        lruService.setMode(coldUser, ChaosMode.NON_JSON_HTML);
        for (int i = 0; i < ChaosStateService.MAX_USERS - 2; i++) {
            lruService.setMode(UUID.randomUUID(), ChaosMode.LATENCY_3S);
        }
        assertThat(lruService.current(hotUser).mode()).isEqualTo(ChaosMode.HTTP_500);
        lruService.setMode(UUID.randomUUID(), ChaosMode.SCHEMA_BREAK_TYPE_FLIP);
        assertThat(lruService.trackedUserCount()).isEqualTo(ChaosStateService.MAX_USERS);
        assertThat(lruService.current(hotUser).mode()).isEqualTo(ChaosMode.HTTP_500);
        assertThat(lruService.current(coldUser).mode()).isEqualTo(ChaosMode.HEALTHY_JSON);
    }

    @Test
    void updatesStateThreadSafelyUnderConcurrentAccess() throws Exception {
        ChaosMode[] modes = ChaosMode.values();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 24; i++) {
                final ChaosMode next = modes[i % modes.length];
                final UUID uid = (i % 2 == 0) ? userId : userBId;
                futures.add(pool.submit(() -> {
                    start.await();
                    var snap = chaosStateService.setMode(next);
                    assertThat(snap.mode()).isEqualTo(next);
                    assertThat(chaosStateService.current().mode()).isNotNull();

                    var userSnap = chaosStateService.setMode(uid, next);
                    assertThat(userSnap.mode()).isEqualTo(next);
                    chaosStateService.recordHit(uid, 200, 12);
                    assertThat(chaosStateService.current(uid).totalHits()).isGreaterThanOrEqualTo(1L);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }
    }

    private org.springframework.test.web.servlet.ResultActions switchModeActions(String mode) throws Exception {
        return mockMvc.perform(put("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"" + mode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value(mode))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
    }

    private MvcResult switchMode(String mode) throws Exception {
        return switchModeActions(mode).andReturn();
    }
}
