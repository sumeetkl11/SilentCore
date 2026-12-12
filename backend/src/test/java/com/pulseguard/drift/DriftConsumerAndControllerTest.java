package com.pulseguard.drift;

import com.pulseguard.auth.*;
import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.checker.CheckEvents;
import com.pulseguard.checker.CheckEvents.*;
import com.pulseguard.checker.CheckResultEntity.*;
import com.pulseguard.incident.*;
import com.pulseguard.incident.IncidentEntity.*;
import com.pulseguard.monitor.*;
import com.pulseguard.monitor.MonitorEntity.*;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DriftConsumerAndControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private SchemaBaselineRepository baselineRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private SchemaInferer schemaInferer;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private DriftConsumer driftConsumer;

    @MockitoBean private StringRedisTemplate stringRedisTemplate;
    @MockitoBean private KafkaTemplate<String, String> kafkaTemplate;

    private UUID userId;
    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        incidentRepository.deleteAll();
        baselineRepository.deleteAll();
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();

        var owner = authService.register(new RegisterRequest("drift@pulseguard.dev", "StrongPassword123!", "Drift Owner"));
        userId = owner.user().id();
        token = owner.accessToken();
        otherToken = authService.register(new RegisterRequest("other@pulseguard.dev", "StrongPassword123!", "Other")).accessToken();
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void learnsFiveSampleBaselineLocksActiveAndIgnoresNon2xxOrInfoOnlyDrift() {
        MonitorEntity monitor = saveMonitor(userId, "Orders API", true);
        MonitorEntity disabled = saveMonitor(userId, "Static Page", false);

        assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 500, CheckOutcome.HTTP_ERROR, ast("{\"id\":1}"), false)))
                .isEqualTo(DriftSeverity.NONE);
        assertThat(driftConsumer.evaluateEvent(event(disabled.getId(), 200, CheckOutcome.SUCCESS, ast("{\"id\":1}"), false)))
                .isEqualTo(DriftSeverity.NONE);
        assertThat(baselineRepository.findByMonitorIdOrderByVersionDesc(monitor.getId())).isEmpty();
        assertThat(baselineRepository.findByMonitorIdOrderByVersionDesc(disabled.getId())).isEmpty();

        for (int i = 1; i <= 4; i++) {
            String json = i <= 2 ? "{\"id\":1,\"tag\":\"fast\"}" : "{\"id\":2}";
            assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 200, CheckOutcome.SUCCESS, ast(json), false)))
                    .isEqualTo(DriftSeverity.LEARNING);
            SchemaBaselineEntity learning = baselineRepository.findTopByMonitorIdOrderByVersionDesc(monitor.getId()).orElseThrow();
            assertThat(learning.isActive()).isFalse();
            assertThat(learning.getSampleCount()).isEqualTo(i);
        }

        assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 200, CheckOutcome.SUCCESS, ast("{\"id\":5}"), false)))
                .isEqualTo(DriftSeverity.LEARNING);
        SchemaBaselineEntity locked = baselineRepository.findByMonitorIdAndActiveTrue(monitor.getId()).orElseThrow();
        assertThat(locked.getVersion()).isEqualTo(1);
        assertThat(locked.getSampleCount()).isEqualTo(5);
        assertThat(locked.getFingerprintSha256()).matches("^[0-9a-f]{64}$");

        assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 200, CheckOutcome.SUCCESS, ast("{\"id\":6,\"tag\":\"ok\"}"), false)))
                .isEqualTo(DriftSeverity.NONE);
        assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 200, CheckOutcome.SUCCESS, ast("{\"id\":7,\"extra\":\"ok\"}"), false)))
                .isEqualTo(DriftSeverity.INFO);

        assertThat(incidentRepository.findByUserIdOrderByOpenedAtDesc(userId)).isEmpty();
        verify(kafkaTemplate, never()).send(eq(CheckEvents.TOPIC_DRIFT_EVENTS), anyString(), anyString());
        assertThat(meterRegistry.get("pulseguard.drift.total").tag("severity", "INFO").counter().count())
                .isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void opensAndUpdatesDriftIncidentEmitsKafkaEventAndFailsOpenOnInfraOutages() throws Exception {
        MonitorEntity monitor = saveMonitor(userId, "Shipping API", true);
        SchemaAstNode baseAst = ast("{\"tracking_id\":\"trk_secret\",\"amount\":10}");
        baselineRepository.save(new SchemaBaselineEntity(
                monitor.getId(), 1, 5, baseAst, schemaInferer.fingerprintSha256(baseAst), true, Instant.now()));

        CheckResultEvent warnEvent = event(monitor.getId(), 200, CheckOutcome.SUCCESS,
                ast("{\"tracking_id\":\"secret_val_123\",\"amount\":10.5}"), false);
        driftConsumer.onCheckResult(jsonMapper.writeValueAsString(warnEvent));

        IncidentEntity opened = incidentRepository.findByUserIdOrderByOpenedAtDesc(userId).getFirst();
        assertThat(opened.getKind()).isEqualTo(IncidentKind.SCHEMA_DRIFT);
        assertThat(opened.getSeverity()).isEqualTo(IncidentSeverity.WARNING);
        assertThat(opened.getStructuralDiff().get("changes").get(0).get("changeType").asString()).isEqualTo("NUMERIC_WIDENING");
        assertThat(opened.getCandidateSchemaAst()).isNotNull();
        verify(stringRedisTemplate).delete("pulseguard:dash:" + userId);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(CheckEvents.TOPIC_DRIFT_EVENTS), eq(monitor.getId().toString()), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).doesNotContain("secret_val_123");
        DriftEvent emitted = jsonMapper.readValue(payloadCaptor.getValue(), DriftEvent.class);
        assertThat(emitted.incidentId()).isEqualTo(opened.getId());
        assertThat(emitted.driftSeverity()).isEqualTo(SchemaDriftClassifier.DriftSeverity.WARNING);

        doThrow(new RedisConnectionFailureException("Redis down")).when(stringRedisTemplate).delete(anyString());
        doThrow(new RuntimeException("Kafka down")).when(kafkaTemplate).send(anyString(), anyString(), anyString());

        assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 200, CheckOutcome.SUCCESS, null, true)))
                .isEqualTo(DriftSeverity.BREAKING);
        IncidentEntity escalated = incidentRepository.findById(opened.getId()).orElseThrow();
        assertThat(escalated.getSeverity()).isEqualTo(IncidentSeverity.BREAKING);
        assertThat(escalated.getStructuralDiff().get("changes").get(0).get("changeType").asString()).isEqualTo("NON_JSON_RESPONSE");
    }

    @Test
    void baselineAcceptRotatesActiveBaselineResolvesIncidentAndEnforcesOwnership() throws Exception {
        MonitorEntity monitor = saveMonitor(userId, "Payments API", true);
        MonitorEntity otherMonitor = saveMonitor(userId, "Other API", true);
        SchemaAstNode v1Ast = ast("{\"id\":1,\"status\":\"ok\"}");
        SchemaBaselineEntity v1 = baselineRepository.save(new SchemaBaselineEntity(
                monitor.getId(), 1, 5, v1Ast, schemaInferer.fingerprintSha256(v1Ast), true, Instant.now()));

        SchemaAstNode candidateAst = ast("{\"order_id\":1,\"status\":\"ok\"}");
        IncidentEntity driftIncident = incidentRepository.save(new IncidentEntity(
                monitor.getId(), userId, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.BREAKING,
                "Required field $.id removed", jsonMapper.readTree("{\"changes\":[]}"),
                jsonMapper.valueToTree(candidateAst), IncidentStatus.OPEN, null, Instant.now(), null));
        IncidentEntity downtimeIncident = incidentRepository.save(new IncidentEntity(
                monitor.getId(), userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL,
                "3 failures", null, null, IncidentStatus.OPEN, null, Instant.now(), null));

        postJson("/api/v1/monitors/" + monitor.getId() + "/baseline/accept", otherToken,
                "{\"incidentId\":\"" + driftIncident.getId() + "\"}").andExpect(status().isNotFound());
        postJson("/api/v1/monitors/" + monitor.getId() + "/baseline/accept", token,
                "{\"incidentId\":\"" + downtimeIncident.getId() + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"));
        postJson("/api/v1/monitors/" + otherMonitor.getId() + "/baseline/accept", token,
                "{\"incidentId\":\"" + driftIncident.getId() + "\"}").andExpect(status().isBadRequest());

        postJson("/api/v1/monitors/" + monitor.getId() + "/baseline/accept", token,
                "{\"incidentId\":\"" + driftIncident.getId() + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monitorId").value(monitor.getId().toString()))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.sampleCount").value(5))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.fingerprintSha256").value(schemaInferer.fingerprintSha256(candidateAst)));

        assertThat(baselineRepository.findById(v1.getId()).orElseThrow().isActive()).isFalse();
        assertThat(incidentRepository.findById(driftIncident.getId()).orElseThrow().getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(driftConsumer.evaluateEvent(event(monitor.getId(), 200, CheckOutcome.SUCCESS, candidateAst, false)))
                .isEqualTo(DriftSeverity.NONE);
    }

    @Test
    void incidentEndpointsFilterInspectResolveAndEnforceTenantIsolation() throws Exception {
        MonitorEntity monitor = saveMonitor(userId, "Checkout Gateway", true);
        JsonNode diff = jsonMapper.readTree("{\"diffFingerprint\":\"abc\",\"changes\":[]}");
        IncidentEntity driftOpen = incidentRepository.save(new IncidentEntity(
                monitor.getId(), userId, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.BREAKING,
                "Field removed", diff, jsonMapper.readTree("{\"nodeKind\":\"OBJECT\"}"),
                IncidentStatus.OPEN, null, Instant.now().minusSeconds(30), null));
        incidentRepository.save(new IncidentEntity(
                monitor.getId(), userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL,
                "Origin 500", null, null, IncidentStatus.RESOLVED, "Restarted", Instant.now().minusSeconds(60), Instant.now()));

        mockMvc.perform(get("/api/v1/incidents").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].monitorName").value("Checkout Gateway"));
        mockMvc.perform(get("/api/v1/incidents?status=OPEN&kind=SCHEMA_DRIFT").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(driftOpen.getId().toString()));
        mockMvc.perform(get("/api/v1/incidents/{id}", driftOpen.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.monitorName").value("Checkout Gateway"))
                .andExpect(jsonPath("$.structuralDiff.diffFingerprint").value("abc"))
                .andExpect(jsonPath("$.similarIncidents").isEmpty()).andExpect(jsonPath("$.deliveries").isEmpty());

        mockMvc.perform(get("/api/v1/incidents/{id}", driftOpen.getId()).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        postJson("/api/v1/incidents/" + driftOpen.getId() + "/resolve", otherToken, "{\"resolutionNote\":\"Nope\"}")
                .andExpect(status().isNotFound());

        postJson("/api/v1/incidents/" + driftOpen.getId() + "/resolve", token, "{\"resolutionNote\":\"Deployed hotfix\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolutionNote").value("Deployed hotfix")).andExpect(jsonPath("$.resolvedAt").isNotEmpty());
    }

    private ResultActions postJson(String url, String jwt, String body) throws Exception {
        return mockMvc.perform(post(url).header("Authorization", "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MonitorEntity saveMonitor(UUID ownerId, String name, boolean driftEnabled) {
        return monitorRepository.save(new MonitorEntity(
                ownerId, name, "https://api.example.com/health", HttpMethod.GET, null, null, List.of(),
                PresetMode.STANDARD, 60, 1500, 8000, driftEnabled, HealthState.UP, 0, false,
                Instant.now().plusSeconds(60), Instant.now()));
    }

    private SchemaAstNode ast(String json) {
        return schemaInferer.inferSample(jsonMapper.readTree(json));
    }

    private CheckResultEvent event(UUID monitorId, int status, CheckOutcome outcome, SchemaAstNode ast, boolean nonJson) {
        return new CheckResultEvent(UUID.randomUUID(), monitorId, userId, Instant.now(), status, 80, 50,
                outcome, null, ast, nonJson);
    }
}
