package com.pulseguard.checker;

import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.*;
import com.pulseguard.checker.CheckEvents.*;
import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.SafeHttpProber.*;
import com.pulseguard.common.*;
import com.pulseguard.drift.SchemaInferer;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentEntity.*;
import com.pulseguard.incident.IncidentRepository;
import com.pulseguard.monitor.*;
import com.pulseguard.monitor.MonitorEntity.*;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LeaseWorkerAndStateConsumerTest {

    private static final String TARGET_URL = "https://api.example.com/health";

    @Autowired private MockMvc mockMvc;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;
    @Autowired private MonitorRepository monitorRepository;
    @Autowired private CheckResultRepository checkResultRepository;
    @Autowired private CheckRollupRepository checkRollupRepository;
    @Autowired private IncidentRepository incidentRepository;
    @Autowired private AesGcmCryptoService cryptoService;
    @Autowired private SchemaInferer schemaInferer;
    @Autowired private TelemetryMeters telemetryMeters;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private LeaseWorker leaseWorker;
    @Autowired private StateMachineConsumer stateMachineConsumer;
    @Autowired private RollupAndRetentionService rollupAndRetentionService;
    @Autowired private ObjectProvider<KafkaTemplate<String, String>> kafkaProvider;

    @MockitoBean private SafeHttpProber safeHttpProber;
    @MockitoBean private StringRedisTemplate stringRedisTemplate;
    @MockitoBean private KafkaTemplate<String, String> kafkaTemplate;

    private UUID userId;
    private String token;

    @BeforeEach
    void setUp() {
        incidentRepository.deleteAll();
        checkResultRepository.deleteAll();
        checkRollupRepository.deleteAll();
        monitorRepository.deleteAll();
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();

        var session = authService.register(new RegisterRequest("worker@pulseguard.dev", "StrongPassword123!", "Worker Owner"));
        userId = session.user().id();
        token = session.accessToken();
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    @Test
    void leaseWorkerRunsProbesOnVirtualThreadsDecryptsHeadersAndEmitsValueFreeKafkaEvent() throws Exception {
        MonitorEntity m = createMonitor(HealthState.PENDING, Instant.now().minusSeconds(12),
                cryptoService.encryptJsonMap(Map.of("X-Api-Key", "super-secret-value")));
        AtomicBoolean ranOnVirtualThread = new AtomicBoolean(false);
        JsonNode rawBody = jsonMapper.readTree("{\"userEmail\":\"alice@secret.com\",\"balance\":99123}");
        when(safeHttpProber.probe(any(ProbeRequest.class))).thenAnswer(inv -> {
            ranOnVirtualThread.set(Thread.currentThread().isVirtual());
            ProbeRequest req = inv.getArgument(0);
            assertThat(req.headers()).containsEntry("X-Api-Key", "super-secret-value");
            return new ProbeOutcome(CheckOutcome.SUCCESS, 200, 84, 42, null, rawBody, false, Instant.now());
        });

        int leased = leaseWorker.pollDueMonitorsOnce();

        assertThat(leased).isEqualTo(1);
        assertThat(ranOnVirtualThread.get()).isTrue();
        MonitorEntity updated = monitorRepository.findById(m.getId()).orElseThrow();
        assertThat(updated.getLeaseUntil()).isAfter(Instant.now());

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(CheckEvents.TOPIC_CHECK_RESULTS), eq(m.getId().toString()), payloadCaptor.capture());
        String payload = payloadCaptor.getValue();
        assertThat(payload).doesNotContain("alice@secret.com").doesNotContain("99123").doesNotContain("super-secret-value");
        CheckResultEvent evt = jsonMapper.readValue(payload, CheckResultEvent.class);
        assertThat(evt.inferredSampleAst()).isNotNull();
        assertThat(meterRegistry.get("pulseguard.checks.total").tag("outcome", "SUCCESS").counter().count())
                .isGreaterThanOrEqualTo(1.0);

        // Verify SchedulerPauseProbe skips periodic leasing while checkNow still runs.
        when(safeHttpProber.probe(any())).thenReturn(
                new ProbeOutcome(CheckOutcome.SUCCESS, 200, 40, 50, null, null, false, Instant.now()));
        MonitorEntity pausedCandidate = createMonitor(HealthState.PENDING, Instant.now().minusSeconds(5), null);
        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        bf.addBean("pauseProbe", (LeaseWorker.SchedulerPauseProbe) (wsId, uid) -> false);
        LeaseWorker pausedWorker = new LeaseWorker(monitorRepository, transactionTemplate, safeHttpProber,
                cryptoService, schemaInferer, telemetryMeters, stateMachineConsumer,
                kafkaProvider, bf.getBeanProvider(LeaseWorker.SchedulerPauseProbe.class), jsonMapper);
        assertThat(pausedWorker.pollDueMonitorsOnce()).isZero();
        assertThat(pausedWorker.checkNow(userId, pausedCandidate.getId()).healthState()).isEqualTo(HealthState.UP);
    }

    @Test
    void stateConsumerSkipsRedisOnSteadyGreenManagesIncidentsAndSslExpiry() throws Exception {
        MonitorEntity m = createMonitor(HealthState.UP, Instant.now().plusSeconds(60), null);
        String cacheKey = "pulseguard:dash:" + userId;

        stateMachineConsumer.onCheckResult(jsonMapper.writeValueAsString(new CheckResultEvent(
                UUID.randomUUID(), m.getId(), userId, Instant.now(), 200, 55, 45, CheckOutcome.SUCCESS, null, null)));
        verifyNoInteractions(stringRedisTemplate);
        assertThat(monitorRepository.findById(m.getId()).orElseThrow().getLeaseUntil()).isNull();

        for (int i = 0; i < 3; i++) {
            stateMachineConsumer.onCheckResult(jsonMapper.writeValueAsString(new CheckResultEvent(
                    UUID.randomUUID(), m.getId(), userId, Instant.now().plusSeconds(i + 1),
                    500, 320, 10, CheckOutcome.HTTP_ERROR, "HTTP_500", null)));
        }

        MonitorEntity down = monitorRepository.findById(m.getId()).orElseThrow();
        assertThat(down.getHealthState()).isEqualTo(HealthState.CONFIRMED_DOWN);
        assertThat(down.getSslDaysRemaining()).isEqualTo(10);
        verify(stringRedisTemplate, org.mockito.Mockito.times(2)).delete(cacheKey);
        List<IncidentEntity> incidents = incidentRepository.findByUserIdOrderByOpenedAtDesc(userId);
        assertThat(incidents).extracting(IncidentEntity::getKind)
                .containsExactlyInAnyOrder(IncidentKind.DOWNTIME, IncidentKind.SSL_EXPIRY);

        ArgumentCaptor<String> alertCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate, org.mockito.Mockito.atLeast(2))
                .send(eq(CheckEvents.TOPIC_STATE_ALERTS), eq(m.getId().toString()), alertCaptor.capture());
        List<StateAlertEvent> alerts = alertCaptor.getAllValues().stream()
                .map(s -> jsonMapper.readValue(s, StateAlertEvent.class)).toList();
        assertThat(alerts).extracting(StateAlertEvent::transition).contains("CONFIRMED_DOWN", "SSL_EXPIRY");

        clearInvocations(stringRedisTemplate, kafkaTemplate);
        stateMachineConsumer.onCheckResult(jsonMapper.writeValueAsString(new CheckResultEvent(
                UUID.randomUUID(), m.getId(), userId, Instant.now().plusSeconds(10),
                200, 60, 60, CheckOutcome.SUCCESS, null, null)));
        MonitorEntity recovered = monitorRepository.findById(m.getId()).orElseThrow();
        assertThat(recovered.getHealthState()).isEqualTo(HealthState.RECOVERED);
        assertThat(incidentRepository.findByUserIdAndStatusOrderByOpenedAtDesc(userId, IncidentStatus.OPEN)).isEmpty();
        verify(kafkaTemplate).send(eq(CheckEvents.TOPIC_STATE_ALERTS), eq(m.getId().toString()), anyString());
    }

    @Test
    void rollupsComputeRealP95AndRetentionPurgesOlderThan48Hours() {
        MonitorEntity m = createMonitor(HealthState.UP, Instant.now(), null);
        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(2, ChronoUnit.HOURS);
        for (int i = 1; i <= 20; i++) {
            CheckOutcome outcome = i <= 19 ? CheckOutcome.SUCCESS : CheckOutcome.HTTP_ERROR;
            checkResultRepository.save(new CheckResultEntity(m.getId(), 200, i * 10, outcome,
                    CheckResultEntity.DriftSeverity.NONE, null, hour.plusSeconds(i)));
        }
        checkResultRepository.save(new CheckResultEntity(m.getId(), 200, 50, CheckOutcome.SUCCESS,
                CheckResultEntity.DriftSeverity.NONE, null, Instant.now().minus(49, ChronoUnit.HOURS)));

        int aggregated = rollupAndRetentionService.aggregateHour(hour);
        int purged = rollupAndRetentionService.purgeExpiredChecks();

        assertThat(aggregated).isEqualTo(1);
        assertThat(purged).isEqualTo(1);
        CheckRollupEntity rollup = checkRollupRepository.findByMonitorIdAndBucketHour(m.getId(), hour).orElseThrow();
        assertThat(rollup.getTotalChecks()).isEqualTo(20);
        assertThat(rollup.getSuccessChecks()).isEqualTo(19);
        assertThat(rollup.getP95LatencyMs()).isEqualTo(190);
        assertThat(checkResultRepository.count()).isEqualTo(20);
    }

    @Test
    void historyEndpointsEnforceOwnershipSupportCheckNowFailOpenAndReturnRollups() throws Exception {
        MonitorEntity m = createMonitor(HealthState.PENDING, Instant.now(), null);
        String otherToken = authService.register(
                new RegisterRequest("intruder@pulseguard.dev", "StrongPassword123!", "Other")).accessToken();

        when(safeHttpProber.probe(any())).thenReturn(
                new ProbeOutcome(CheckOutcome.SUCCESS, 200, 75, 50, null, null, false, Instant.now()));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenThrow(new RuntimeException("Broker offline"));

        mockMvc.perform(post("/api/v1/monitors/{id}/check-now", m.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthState").value("UP"))
                .andExpect(jsonPath("$.checkResult.latencyMs").value(75));

        rollupAndRetentionService.aggregateHour(Instant.now().truncatedTo(ChronoUnit.HOURS));

        mockMvc.perform(get("/api/v1/monitors/{id}/checks?limit=10", m.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/monitors/{id}/rollups?hours=24", m.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].uptimePercent").value(100.0))
                .andExpect(jsonPath("$[0].p95LatencyMs").value(75));

        mockMvc.perform(post("/api/v1/monitors/{id}/check-now", m.getId()).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/monitors/{id}/checks", m.getId()).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
    }

    private MonitorEntity createMonitor(HealthState state, Instant nextCheckAt, byte[] encHeaders) {
        return monitorRepository.save(new MonitorEntity(
                userId, "Payments API", TARGET_URL, HttpMethod.GET, null, encHeaders,
                encHeaders == null ? List.of() : List.of("X-Api-Key"), PresetMode.STANDARD,
                60, 1500, 8000, true, state, 0, false, nextCheckAt, Instant.now()));
    }
}
