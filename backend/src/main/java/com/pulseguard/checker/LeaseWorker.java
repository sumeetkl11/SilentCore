package com.pulseguard.checker;

import com.pulseguard.checker.CheckEvents.CheckExecutionDto;
import com.pulseguard.checker.CheckEvents.CheckResultEvent;
import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.CheckResultEntity.DriftSeverity;
import com.pulseguard.checker.SafeHttpProber.ProbeOutcome;
import com.pulseguard.checker.SafeHttpProber.ProbeRequest;
import com.pulseguard.common.AesGcmCryptoService;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.TelemetryMeters;
import com.pulseguard.drift.SchemaAstNode;
import com.pulseguard.drift.SchemaInferer;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.JourneyStep;
import com.pulseguard.monitor.MonitorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * Leases due monitors with SKIP LOCKED, runs HTTP probes on Java 21 virtual threads, and emits check events.
 */
@Service
public class LeaseWorker {

    private static final Logger log = LoggerFactory.getLogger(LeaseWorker.class);
    private static final int BATCH_SIZE = 20;
    private static final long LEASE_SECONDS = 30L;

    @FunctionalInterface
    public interface SchedulerPauseProbe {
        boolean isSchedulerEnabled(UUID workspaceId, UUID userId);
    }

    @FunctionalInterface
    public interface DriftCheckProbe {
        DriftSeverity evaluateEvent(CheckResultEvent event);
    }

    private record LeasedTask(
            UUID id, UUID userId, String targetUrl, HttpMethod httpMethod, String requestBody,
            byte[] encryptedHeaders, int timeoutMs, int degradedLatencyMs, boolean driftDetectionEnabled,
            List<JourneyStep> journeySteps) {
        static LeasedTask from(MonitorEntity m) {
            return new LeasedTask(m.getId(), m.getUserId(), m.getTargetUrl(), m.getHttpMethod(),
                    m.getRequestBody(), m.getEncryptedHeaders(), m.getTimeoutMs(),
                    m.getDegradedLatencyMs(), m.isDriftDetectionEnabled(), m.getJourneySteps());
        }
    }

    private final MonitorRepository monitorRepository;
    private final TransactionTemplate transactionTemplate;
    private final SafeHttpProber safeHttpProber;
    private final AesGcmCryptoService cryptoService;
    private final SchemaInferer schemaInferer;
    private final TelemetryMeters telemetryMeters;
    private final StateMachineConsumer stateMachineConsumer;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectProvider<SchedulerPauseProbe> schedulerPauseProbeProvider;
    private final ObjectProvider<DriftCheckProbe> driftCheckProbeProvider;
    private final ObjectProvider<JourneyStepRunner> journeyRunnerProvider;
    private final String probeRegion;
    private final JsonMapper jsonMapper;
    private final Clock clock = Clock.systemUTC();

    public LeaseWorker(
            MonitorRepository monitorRepository,
            TransactionTemplate transactionTemplate,
            SafeHttpProber safeHttpProber,
            AesGcmCryptoService cryptoService,
            SchemaInferer schemaInferer,
            TelemetryMeters telemetryMeters,
            StateMachineConsumer stateMachineConsumer,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            ObjectProvider<SchedulerPauseProbe> schedulerPauseProbeProvider,
            JsonMapper jsonMapper) {
        this(monitorRepository, transactionTemplate, safeHttpProber, cryptoService, schemaInferer,
                telemetryMeters, stateMachineConsumer, kafkaTemplateProvider, schedulerPauseProbeProvider,
                null, null, "PRIMARY", jsonMapper);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LeaseWorker(
            MonitorRepository monitorRepository,
            TransactionTemplate transactionTemplate,
            SafeHttpProber safeHttpProber,
            AesGcmCryptoService cryptoService,
            SchemaInferer schemaInferer,
            TelemetryMeters telemetryMeters,
            StateMachineConsumer stateMachineConsumer,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            ObjectProvider<SchedulerPauseProbe> schedulerPauseProbeProvider,
            ObjectProvider<DriftCheckProbe> driftCheckProbeProvider,
            ObjectProvider<JourneyStepRunner> journeyRunnerProvider,
            @Value("${pulseguard.checker.region:PRIMARY}") String probeRegion,
            JsonMapper jsonMapper) {
        this.monitorRepository = monitorRepository;
        this.transactionTemplate = transactionTemplate;
        this.safeHttpProber = safeHttpProber;
        this.cryptoService = cryptoService;
        this.schemaInferer = schemaInferer;
        this.telemetryMeters = telemetryMeters;
        this.stateMachineConsumer = stateMachineConsumer;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.schedulerPauseProbeProvider = schedulerPauseProbeProvider;
        this.driftCheckProbeProvider = driftCheckProbeProvider;
        this.journeyRunnerProvider = journeyRunnerProvider;
        this.probeRegion = (probeRegion == null || probeRegion.isBlank()) ? "PRIMARY" : probeRegion.trim();
        this.jsonMapper = jsonMapper;
    }

    @Scheduled(fixedDelay = 5000)
    public void pollDueMonitors() {
        pollDueMonitorsOnce();
    }

    public int pollDueMonitorsOnce() {
        List<LeasedTask> tasks = leaseBatch();
        if (tasks.isEmpty()) {
            return 0;
        }
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (LeasedTask task : tasks) {
                executor.submit(() -> publishCheckResultFailOpen(probeAndRecord(task)));
            }
        }
        return tasks.size();
    }

    public CheckExecutionDto checkNow(UUID userId, UUID monitorId) {
        MonitorEntity monitor = monitorRepository.findById(monitorId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));
        if (monitor.getWorkspaceId() == null && !userId.equals(monitor.getUserId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
        }
        CheckResultEvent event = probeAndRecord(LeasedTask.from(monitor));
        CheckExecutionDto execution = stateMachineConsumer.processCheckEvent(event);
        DriftCheckProbe driftProbe = driftCheckProbeProvider == null ? null : driftCheckProbeProvider.getIfAvailable();
        DriftSeverity driftSeverity = driftProbe != null ? driftProbe.evaluateEvent(event) : execution.driftSeverity();
        publishCheckResultFailOpen(event);
        return new CheckExecutionDto(execution.checkResult(), execution.healthState(), driftSeverity);
    }

    private List<LeasedTask> leaseBatch() {
        Instant now = clock.instant();
        SchedulerPauseProbe pauseProbe = schedulerPauseProbeProvider.getIfAvailable();
        List<LeasedTask> leased = new ArrayList<>();
        double[] maxLag = {0.0};

        transactionTemplate.executeWithoutResult(status -> {
            List<MonitorEntity> due = monitorRepository.leaseDueMonitors(now, BATCH_SIZE);
            List<MonitorEntity> activeToSave = new ArrayList<>();
            for (MonitorEntity m : due) {
                if (pauseProbe != null && !pauseProbe.isSchedulerEnabled(m.getWorkspaceId(), m.getUserId())) {
                    continue;
                }
                m.setLeaseUntil(now.plusSeconds(LEASE_SECONDS));
                activeToSave.add(m);
                leased.add(LeasedTask.from(m));
                double lag = Math.max(0.0, Duration.between(m.getNextCheckAt(), now).toMillis() / 1000.0);
                if (lag > maxLag[0]) {
                    maxLag[0] = lag;
                }
            }
            if (!activeToSave.isEmpty()) {
                monitorRepository.saveAll(activeToSave);
            }
        });

        if (!leased.isEmpty()) {
            telemetryMeters.recordSchedulerLag(maxLag[0]);
        }
        return leased;
    }

    private CheckResultEvent probeAndRecord(LeasedTask task) {
        Map<String, String> headers;
        try {
            headers = cryptoService.decryptJsonMap(task.encryptedHeaders());
        } catch (RuntimeException ex) {
            log.warn("Failed to decrypt headers for monitor {}", task.id(), ex);
            telemetryMeters.recordCheck(CheckOutcome.NETWORK_ERROR.name(), Duration.ZERO);
            return new CheckResultEvent(UUID.randomUUID(), task.id(), task.userId(), clock.instant(),
                    null, 0, null, CheckOutcome.NETWORK_ERROR, "HEADER_DECRYPT_ERROR", null, false);
        }

        ProbeOutcome outcome = safeHttpProber.probe(new ProbeRequest(
                task.targetUrl(), task.httpMethod().name(), task.requestBody(),
                headers, task.timeoutMs(), task.degradedLatencyMs(), task.driftDetectionEnabled()));
        JourneyStepRunner jr = journeyRunnerProvider == null ? null : journeyRunnerProvider.getIfAvailable();
        if (jr != null && task.journeySteps() != null && !task.journeySteps().isEmpty()) {
            outcome = jr.executeRemainingSteps(safeHttpProber, outcome, task.journeySteps(), headers, task.timeoutMs(), task.degradedLatencyMs());
        }
        telemetryMeters.recordCheck(outcome.outcome().name(), Duration.ofMillis(outcome.latencyMs()));

        SchemaAstNode inferredAst = (outcome.parsedJson() != null && task.driftDetectionEnabled())
                ? schemaInferer.inferSample(outcome.parsedJson())
                : null;

        return new CheckResultEvent(
                UUID.randomUUID(), task.id(), task.userId(), outcome.checkedAt(),
                outcome.statusCode(), outcome.latencyMs(), outcome.sslDaysRemaining(),
                outcome.outcome(), outcome.errorCode(), inferredAst, outcome.nonJsonBody(),
                outcome.sslIssuer(), outcome.sslExpiresAt(), probeRegion);
    }

    private void publishCheckResultFailOpen(CheckResultEvent event) {
        KafkaTemplate<String, String> kafka = kafkaTemplateProvider.getIfAvailable();
        if (kafka == null) {
            return;
        }
        try {
            kafka.send(CheckEvents.TOPIC_CHECK_RESULTS, event.monitorId().toString(), jsonMapper.writeValueAsString(event));
        } catch (RuntimeException ex) {
            log.warn("Fail-open Kafka publish failed for monitor {}", event.monitorId(), ex);
        }
    }
}
