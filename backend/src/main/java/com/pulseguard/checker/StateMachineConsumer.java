package com.pulseguard.checker;

import com.pulseguard.checker.CheckEvents.CheckExecutionDto;
import com.pulseguard.checker.CheckEvents.CheckResultDto;
import com.pulseguard.checker.CheckEvents.CheckResultEvent;
import com.pulseguard.checker.CheckEvents.StateAlertEvent;
import com.pulseguard.checker.CheckResultEntity.DriftSeverity;
import com.pulseguard.checker.MonitorStateMachine.MonitorSnapshot;
import com.pulseguard.checker.MonitorStateMachine.TransitionResult;
import com.pulseguard.common.RealtimeEventBus;
import com.pulseguard.common.RealtimeEventBus.RealtimeMonitorEvent;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persists check outcomes, advances the anti-flapping state machine, manages incidents, and emits alerts.
 */
@Service
public class StateMachineConsumer {

    private static final Logger log = LoggerFactory.getLogger(StateMachineConsumer.class);
    private static final String CACHE_PREFIX = "pulseguard:dash:";
    private static final int SSL_EXPIRY_MAX_DAYS = 30;
    private static final int CONFIRMATION_RETRY_MAX_SECONDS = 10;
    private static final int MAX_SEEN_EVENTS = 1024;

    private final MonitorRepository monitorRepository;
    private final CheckResultRepository checkResultRepository;
    private final MonitorStateMachine stateMachine;
    private final IncidentService incidentService;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectProvider<RealtimeEventBus> realtimeEventBusProvider;
    private final JsonMapper jsonMapper;
    private final Map<UUID, Boolean> processedEventIds = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                    return size() > MAX_SEEN_EVENTS;
                }
            });

    public StateMachineConsumer(
            MonitorRepository monitorRepository,
            CheckResultRepository checkResultRepository,
            MonitorStateMachine stateMachine,
            IncidentService incidentService,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            JsonMapper jsonMapper) {
        this(monitorRepository, checkResultRepository, stateMachine, incidentService,
                redisTemplateProvider, kafkaTemplateProvider, null, jsonMapper);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public StateMachineConsumer(
            MonitorRepository monitorRepository,
            CheckResultRepository checkResultRepository,
            MonitorStateMachine stateMachine,
            IncidentService incidentService,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            ObjectProvider<RealtimeEventBus> realtimeEventBusProvider,
            JsonMapper jsonMapper) {
        this.monitorRepository = monitorRepository;
        this.checkResultRepository = checkResultRepository;
        this.stateMachine = stateMachine;
        this.incidentService = incidentService;
        this.redisTemplateProvider = redisTemplateProvider;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.realtimeEventBusProvider = realtimeEventBusProvider;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = CheckEvents.TOPIC_CHECK_RESULTS, groupId = "pulseguard-state-machine")
    public void onCheckResult(String payload) {
        CheckResultEvent event = jsonMapper.readValue(payload, CheckResultEvent.class);
        processCheckEvent(event);
    }

    @Transactional
    public CheckExecutionDto processCheckEvent(CheckResultEvent event) {
        if (event == null || event.monitorId() == null) {
            return null;
        }
        // Guard against double-processing when checkNow executes synchronously and also emits to Kafka.
        if (event.eventId() != null && processedEventIds.putIfAbsent(event.eventId(), Boolean.TRUE) != null) {
            return null;
        }
        MonitorEntity monitor = monitorRepository.findById(event.monitorId()).orElse(null);
        if (monitor == null) {
            return null;
        }

        Instant checkedAt = event.checkedAt() != null ? event.checkedAt() : Instant.now();
        CheckResultEntity checkEntity = new CheckResultEntity(
                monitor.getId(), event.statusCode(), event.latencyMs(),
                event.outcome(), DriftSeverity.NONE, event.errorCode(), checkedAt);
        checkEntity.setProbeRegion(event.probeRegion());
        CheckResultEntity savedCheck = checkResultRepository.save(checkEntity);

        TransitionResult transition = stateMachine.evaluate(
                new MonitorSnapshot(toMachineState(monitor.getHealthState()),
                        monitor.getConsecutiveFailures(), monitor.isPaused()),
                event.outcome());

        Integer previousSslDays = monitor.getSslDaysRemaining();
        monitor.setHealthState(toEntityState(transition.nextState()));
        monitor.setConsecutiveFailures(transition.consecutiveFailures());
        if (event.sslDaysRemaining() != null) monitor.setSslDaysRemaining(event.sslDaysRemaining());
        if (event.sslIssuer() != null) monitor.setSslIssuer(event.sslIssuer());
        if (event.sslExpiresAt() != null) monitor.setSslExpiresAt(event.sslExpiresAt());
        monitor.setLeaseUntil(null);
        long delaySeconds = transition.scheduleConfirmationRetry()
                ? Math.min(monitor.getIntervalSeconds(), CONFIRMATION_RETRY_MAX_SECONDS)
                : monitor.getIntervalSeconds();
        monitor.setNextCheckAt(checkedAt.plusSeconds(delaySeconds));
        monitor.setUpdatedAt(checkedAt);
        monitorRepository.save(monitor);

        handleDowntimeIncidentAndAlert(monitor, event, transition, checkedAt);
        handleSslExpiry(monitor, event.sslDaysRemaining(), previousSslDays, checkedAt);

        if (transition.stateChanged()) {
            evictDashboardCache(monitor.getWorkspaceId(), monitor.getUserId());
            if (realtimeEventBusProvider != null) {
                realtimeEventBusProvider.ifAvailable(bus -> bus.publishMonitorUpdate(new RealtimeMonitorEvent(
                        monitor.getWorkspaceId(), monitor.getId(), monitor.getHealthState().name(),
                        monitor.getSslDaysRemaining(), savedCheck.getProbeRegion(), checkedAt)));
            }
        }
        return new CheckExecutionDto(CheckResultDto.from(savedCheck), monitor.getHealthState(), savedCheck.getDriftSeverity());
    }

    private void handleDowntimeIncidentAndAlert(
            MonitorEntity monitor, CheckResultEvent event, TransitionResult transition, Instant checkedAt) {
        UUID incidentId = null;
        String summary = buildSummary(monitor, event, transition);
        if (transition.openIncident()) {
            IncidentEntity opened = incidentService.openOrUpdateActiveIncident(
                    monitor.getId(), monitor.getUserId(), IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, summary);
            incidentId = opened.getId();
        } else if (transition.resolveIncident()) {
            List<IncidentEntity> resolved = incidentService.resolveOpenIncidentsForMonitor(
                    monitor.getId(), IncidentKind.DOWNTIME, "Monitor recovered with healthy check");
            if (!resolved.isEmpty()) {
                incidentId = resolved.get(0).getId();
            }
        }
        if (transition.emitAlert()) {
            IncidentSeverity sev = transition.nextState() == MonitorStateMachine.HealthState.CONFIRMED_DOWN
                    ? IncidentSeverity.CRITICAL : IncidentSeverity.INFO;
            publishAlertFailOpen(new StateAlertEvent(
                    UUID.randomUUID(), incidentId, monitor.getId(), monitor.getUserId(),
                    monitor.getName(), transition.nextState().name(), sev, summary, checkedAt));
        }
    }

    private void handleSslExpiry(MonitorEntity monitor, Integer sslDays, Integer previousSslDays, Instant checkedAt) {
        if (sslDays == null) return;
        if (sslDays <= SSL_EXPIRY_MAX_DAYS) {
            IncidentSeverity sev = sslSeverityForDays(sslDays);
            int stage = sslStage(sslDays);
            int prevStage = previousSslDays == null ? 0 : sslStage(previousSslDays);
            String summary = sslDays <= 0
                    ? "TLS certificate expired (" + sslDays + " days)"
                    : "TLS certificate expires in " + sslDays + " days"
                      + (monitor.getSslIssuer() != null ? " [" + truncate(monitor.getSslIssuer(), 60) + "]" : "");
            IncidentEntity incident = incidentService.openOrUpdateActiveIncident(
                    monitor.getId(), monitor.getUserId(), IncidentKind.SSL_EXPIRY, sev, truncate(summary, 280));
            if (stage > prevStage) {
                publishAlertFailOpen(new StateAlertEvent(
                        UUID.randomUUID(), incident.getId(), monitor.getId(), monitor.getUserId(),
                        monitor.getName(), "SSL_EXPIRY", sev, summary, checkedAt));
            }
        } else {
            incidentService.resolveOpenIncidentsForMonitor(
                    monitor.getId(), IncidentKind.SSL_EXPIRY, "TLS certificate renewed (" + sslDays + " days remaining)");
        }
    }

    private static IncidentSeverity sslSeverityForDays(int days) {
        return days <= 7 ? IncidentSeverity.CRITICAL : (days <= 14 ? IncidentSeverity.WARNING : IncidentSeverity.INFO);
    }

    private static int sslStage(int days) {
        return days <= 7 ? 3 : (days <= 14 ? 2 : (days <= 30 ? 1 : 0));
    }

    private void evictDashboardCache(UUID workspaceId, UUID userId) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) return;
        try {
            if (workspaceId != null) redis.delete("pulseguard:dash:ws:" + workspaceId);
            redis.delete(CACHE_PREFIX + userId);
        } catch (DataAccessException ex) { log.warn("Failed to evict dashboard cache for user {}", userId, ex); }
    }

    private void publishAlertFailOpen(StateAlertEvent event) {
        KafkaTemplate<String, String> kafka = kafkaTemplateProvider.getIfAvailable();
        if (kafka == null) return;
        try {
            kafka.send(CheckEvents.TOPIC_STATE_ALERTS, event.monitorId().toString(), jsonMapper.writeValueAsString(event));
        } catch (RuntimeException ex) { log.warn("Fail-open alert publish failed for monitor {}", event.monitorId(), ex); }
    }

    private static String buildSummary(MonitorEntity monitor, CheckResultEvent event, TransitionResult transition) {
        if (transition.nextState() == MonitorStateMachine.HealthState.RECOVERED) {
            return truncate(monitor.getName() + " recovered (" + event.latencyMs() + "ms)", 280);
        }
        String reason = event.errorCode() != null ? event.errorCode() : event.outcome().name();
        return truncate(transition.consecutiveFailures() + " consecutive failures (" + reason + ", " + event.latencyMs() + "ms)", 280);
    }

    private static String truncate(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }

    private static MonitorStateMachine.HealthState toMachineState(HealthState s) {
        return s == null ? MonitorStateMachine.HealthState.PENDING : MonitorStateMachine.HealthState.valueOf(s.name());
    }

    private static HealthState toEntityState(MonitorStateMachine.HealthState s) { return HealthState.valueOf(s.name()); }
}
