package com.pulseguard.monitor;

import com.pulseguard.auth.AuthDtos.AuthSessionDto;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.checker.CheckRollupEntity;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.drift.SchemaAstNode;
import com.pulseguard.drift.SchemaBaselineEntity;
import com.pulseguard.drift.SchemaBaselineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MonitorDetailPayloadTest {

    private static final String CHAOS_URL = "http://localhost:8080/api/v1/chaos/target";

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private SchemaBaselineRepository baselineRepository;
    @Autowired private CheckRollupRepository rollupRepository;

    @MockitoBean private StringRedisTemplate stringRedisTemplate;

    @BeforeEach
    void setUp() {
        rollupRepository.deleteAll();
        baselineRepository.deleteAll();
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void detailIncludesActiveBaselineAndOrderedRollups() throws Exception {
        AuthSessionDto owner = authService.register(
                new RegisterRequest("detail@pulseguard.dev", "StrongPassword123!", "Detail Owner"));
        String token = owner.accessToken();

        MvcResult created = mockMvc.perform(post("/api/v1/monitors")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Detail API","targetUrl":"%s","httpMethod":"GET",
                                "presetMode":"STANDARD","intervalSeconds":60,"degradedLatencyMs":1500,
                                "timeoutMs":8000,"driftDetectionEnabled":true}
                                """.formatted(CHAOS_URL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activeBaseline").isEmpty())
                .andExpect(jsonPath("$.recentRollups").isEmpty())
                .andReturn();
        UUID monitorId = UUID.fromString(
                jsonMapper.readTree(created.getResponse().getContentAsString()).get("id").asString());

        SchemaAstNode ast = SchemaAstNode.object(5, 1.0, false, new TreeMap<>(Map.of(
                "status", SchemaAstNode.primitive(
                        Set.of(SchemaAstNode.PrimitiveType.STRING), false, 1.0, 5))));
        baselineRepository.save(new SchemaBaselineEntity(monitorId, 1, 5, ast, "a".repeat(64), true, Instant.now()));

        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS);
        rollupRepository.save(new CheckRollupEntity(monitorId, hour.minus(2, ChronoUnit.HOURS), 10, 9, 120));
        rollupRepository.save(new CheckRollupEntity(monitorId, hour.minus(1, ChronoUnit.HOURS), 10, 10, 95));
        rollupRepository.save(new CheckRollupEntity(monitorId, hour.minus(72, ChronoUnit.HOURS), 10, 0, 500));

        mockMvc.perform(get("/api/v1/monitors/{id}", monitorId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeBaseline.version").value(1))
                .andExpect(jsonPath("$.activeBaseline.sampleCount").value(5))
                .andExpect(jsonPath("$.activeBaseline.active").value(true))
                .andExpect(jsonPath("$.recentRollups.length()").value(2))
                .andExpect(jsonPath("$.recentRollups[0].uptimePercent").value(90.0))
                .andExpect(jsonPath("$.recentRollups[0].p95LatencyMs").value(120))
                .andExpect(jsonPath("$.recentRollups[1].uptimePercent").value(100.0))
                .andExpect(jsonPath("$.recentRollups[1].p95LatencyMs").value(95));
    }

    @Test
    void detailOmitsBaselineWhenNoneActive() throws Exception {
        AuthSessionDto owner = authService.register(
                new RegisterRequest("nobaseline@pulseguard.dev", "StrongPassword123!", "Detail Owner"));
        MvcResult created = mockMvc.perform(post("/api/v1/monitors")
                        .header("Authorization", "Bearer " + owner.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"No Baseline","targetUrl":"%s","httpMethod":"GET",
                                "presetMode":"STANDARD","intervalSeconds":60,"degradedLatencyMs":1500,
                                "timeoutMs":8000,"driftDetectionEnabled":true}
                                """.formatted(CHAOS_URL)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = jsonMapper.readTree(created.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(get("/api/v1/monitors/{id}", id).header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeBaseline").isEmpty())
                .andExpect(jsonPath("$.recentRollups").isEmpty());
    }
}
