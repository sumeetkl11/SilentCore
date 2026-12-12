package com.pulseguard.chaos;

import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.chaos.ChaosStateService.ChaosMode;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    private String token;

    @BeforeEach
    void setUp() {
        chaosStateService.setMode(ChaosMode.HEALTHY_JSON);
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
        token = authService.register(new RegisterRequest(
                "chaos@pulseguard.dev", "StrongPassword123!", "Chaos Operator")).accessToken();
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

        mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.order_id").isString())
                .andExpect(jsonPath("$.data.tracking_id").isString())
                .andExpect(jsonPath("$.data.amount_cents").value(4999))
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void readsAndUpdatesChaosStateAndValidatesMode() throws Exception {
        MvcResult initial = mockMvc.perform(get("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("HEALTHY_JSON"))
                .andExpect(jsonPath("$.targetEndpointUrl").value("http://localhost:8080/api/v1/chaos/target"))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();

        Instant before = Instant.parse(jsonMapper.readTree(initial.getResponse().getContentAsString())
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
        switchMode("HTTP_500");
        mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").isNotEmpty());

        switchMode("LATENCY_3S");
        long startNanos = System.nanoTime();
        mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.tracking_id").isString())
                .andExpect(jsonPath("$.data.amount_cents").value(4999));
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        assertThat(elapsedMs).isGreaterThanOrEqualTo(100L);

        switchMode("SCHEMA_BREAK_MISSING_FIELD");
        mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.order_id").isString())
                .andExpect(jsonPath("$.data.tracking_id").doesNotExist())
                .andExpect(jsonPath("$.data.amount_cents").value(4999))
                .andExpect(jsonPath("$.data.items").isArray());

        switchMode("SCHEMA_BREAK_TYPE_FLIP");
        MvcResult flipped = mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.tracking_id").isString())
                .andReturn();
        JsonNode amountNode = jsonMapper.readTree(flipped.getResponse().getContentAsString())
                .path("data").path("amount_cents");
        assertThat(amountNode.isString()).isTrue();
        assertThat(amountNode.asString()).isEqualTo("4999.00");

        switchMode("NON_JSON_HTML");
        mockMvc.perform(get("/api/v1/chaos/target"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<html")));
    }

    @Test
    void updatesStateThreadSafelyUnderConcurrentAccess() throws Exception {
        ChaosMode[] modes = ChaosMode.values();
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 24; i++) {
                final ChaosMode next = modes[i % modes.length];
                futures.add(pool.submit(() -> {
                    start.await();
                    var snap = chaosStateService.setMode(next);
                    assertThat(snap.mode()).isEqualTo(next);
                    assertThat(chaosStateService.current().mode()).isNotNull();
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        }
    }

    private MvcResult switchMode(String mode) throws Exception {
        return mockMvc.perform(put("/api/v1/chaos/state")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"" + mode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value(mode))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();
    }
}
