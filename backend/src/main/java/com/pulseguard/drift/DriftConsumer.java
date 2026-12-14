package com.pulseguard.drift;

import com.pulseguard.checker.CheckEvents;
import com.pulseguard.checker.CheckEvents.CheckResultEvent;
import com.pulseguard.checker.CheckEvents.DriftEvent;
import com.pulseguard.checker.CheckResultEntity.DriftSeverity;
import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.common.TelemetryMeters;
import com.pulseguard.drift.SchemaDriftClassifier.DriftClassification;
import com.pulseguard.drift.SchemaDriftClassifier.StructuralDiffItem;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Learns N=5 JSON schema baselines and classifies active-baseline schema drift from 2xx probe events.
 */
@Service
public class DriftConsumer implements LeaseWorker.DriftCheckProbe {

    private static final Logger log = LoggerFactory.getLogger(DriftConsumer.class);
    private static final String CACHE_PREFIX = "pulseguard:dash:";
    private static final int LEARNING_TARGET_SAMPLES = 5;
    private static final int MAX_SEEN_EVENTS = 1024;

    private final MonitorRepository monitorRepository;
    private final SchemaBaselineRepository baselineRepository;
    private final SchemaInferer schemaInferer;
    private final SchemaDriftClassifier driftClassifier;
    private final IncidentService incidentService;
    private final TelemetryMeters telemetryMeters;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final JsonMapper jsonMapper;
    private final Map<UUID, Boolean> processedEventIds = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
                    return size() > MAX_SEEN_EVENTS;
                }
            });

    public DriftConsumer(
            MonitorRepository monitorRepository,
            SchemaBaselineRepository baselineRepository,
            SchemaInferer schemaInferer,
            SchemaDriftClassifier driftClassifier,
            IncidentService incidentService,
            TelemetryMeters telemetryMeters,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            JsonMapper jsonMapper) {
        this.monitorRepository = monitorRepository;
        this.baselineRepository = baselineRepository;
        this.schemaInferer = schemaInferer;
        this.driftClassifier = driftClassifier;
        this.incidentService = incidentService;
        this.telemetryMeters = telemetryMeters;
        this.redisTemplateProvider = redisTemplateProvider;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = CheckEvents.TOPIC_CHECK_RESULTS, groupId = "pulseguard-drift-analyzer")
    public void onCheckResult(String payload) {
        evaluateEvent(jsonMapper.readValue(payload, CheckResultEvent.class));
    }

    @Override
    @Transactional
    public DriftSeverity evaluateEvent(CheckResultEvent event) {
        if (event == null || event.monitorId() == null || !is2xx(event.statusCode())) {
            return DriftSeverity.NONE;
        }
        if (event.inferredSampleAst() == null && !event.nonJsonBody()) {
            return DriftSeverity.NONE;
        }
        if (event.eventId() != null && processedEventIds.putIfAbsent(event.eventId(), Boolean.TRUE) != null) {
            return DriftSeverity.NONE;
        }
        MonitorEntity monitor = monitorRepository.findById(event.monitorId()).orElse(null);
        if (monitor == null || !monitor.isDriftDetectionEnabled()) {
            return DriftSeverity.NONE;
        }

        Instant now = (event.checkedAt() != null ? event.checkedAt() : Instant.now()).truncatedTo(ChronoUnit.MICROS);
        Optional<SchemaBaselineEntity> activeOpt = baselineRepository.findByMonitorIdAndActiveTrue(monitor.getId());
        if (activeOpt.isPresent()) {
            return classifyAndNotify(monitor, activeOpt.get(), event, now);
        }
        return learnBaselineSample(monitor, event.inferredSampleAst(), now);
    }

    private DriftSeverity learnBaselineSample(MonitorEntity monitor, SchemaAstNode sampleAst, Instant now) {
        if (sampleAst == null) {
            return DriftSeverity.NONE;
        }
        Optional<SchemaBaselineEntity> latestOpt = baselineRepository.findTopByMonitorIdOrderByVersionDesc(monitor.getId());
        if (latestOpt.isPresent() && !latestOpt.get().isActive() && latestOpt.get().getSampleCount() < LEARNING_TARGET_SAMPLES) {
            SchemaBaselineEntity learning = latestOpt.get();
            SchemaAstNode merged = schemaInferer.merge(learning.getSchemaAst(), sampleAst);
            int nextCount = learning.getSampleCount() + 1;
            learning.recordLearningSample(merged, schemaInferer.fingerprintSha256(merged),
                    nextCount, nextCount >= LEARNING_TARGET_SAMPLES, now);
            baselineRepository.save(learning);
        } else {
            int nextVersion = latestOpt.map(b -> b.getVersion() + 1).orElse(1);
            baselineRepository.save(new SchemaBaselineEntity(
                    monitor.getId(), nextVersion, 1, sampleAst, schemaInferer.fingerprintSha256(sampleAst), false, now));
        }
        telemetryMeters.recordDrift(DriftSeverity.LEARNING.name());
        return DriftSeverity.LEARNING;
    }

    private DriftSeverity classifyAndNotify(
            MonitorEntity monitor, SchemaBaselineEntity baseline, CheckResultEvent event, Instant now) {
        DriftClassification classification = driftClassifier.classify(
                baseline.getSchemaAst(), event.inferredSampleAst(), event.nonJsonBody());
        SchemaDriftClassifier.DriftSeverity sev = classification.severity();
        telemetryMeters.recordDrift(sev.name());

        if (sev == SchemaDriftClassifier.DriftSeverity.WARNING || sev == SchemaDriftClassifier.DriftSeverity.BREAKING) {
            JsonNode diffJson = jsonMapper.valueToTree(classification.payload());
            JsonNode candidateJson = event.inferredSampleAst() != null
                    ? jsonMapper.valueToTree(event.inferredSampleAst()) : null;
            IncidentSeverity incidentSev = sev == SchemaDriftClassifier.DriftSeverity.BREAKING
                    ? IncidentSeverity.BREAKING : IncidentSeverity.WARNING;
            IncidentEntity incident = incidentService.openOrUpdateActiveIncident(
                    monitor.getId(), monitor.getUserId(), IncidentKind.SCHEMA_DRIFT,
                    incidentSev, buildSummary(monitor.getName(), classification), diffJson, candidateJson);

            evictDashboardCache(monitor.getWorkspaceId(), monitor.getUserId());
            publishDriftEventFailOpen(new DriftEvent(
                    UUID.randomUUID(), incident.getId(), monitor.getId(), monitor.getUserId(),
                    monitor.getName(), sev, classification.diffFingerprint(), classification.changes(), now));
        }
        return DriftSeverity.valueOf(sev.name());
    }

    private void evictDashboardCache(UUID workspaceId, UUID userId) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            if (workspaceId != null) redis.delete("pulseguard:dash:ws:" + workspaceId);
            redis.delete(CACHE_PREFIX + userId);
        } catch (DataAccessException ex) {
            log.warn("Failed to evict dashboard cache for user {}", userId, ex);
        }
    }

    private void publishDriftEventFailOpen(DriftEvent event) {
        KafkaTemplate<String, String> kafka = kafkaTemplateProvider.getIfAvailable();
        if (kafka == null) {
            return;
        }
        try {
            kafka.send(CheckEvents.TOPIC_DRIFT_EVENTS, event.monitorId().toString(), jsonMapper.writeValueAsString(event));
        } catch (RuntimeException ex) {
            log.warn("Fail-open drift event publish failed for monitor {}", event.monitorId(), ex);
        }
    }

    private static boolean is2xx(Integer statusCode) {
        return statusCode != null && statusCode >= 200 && statusCode < 300;
    }

    private static String buildSummary(String monitorName, DriftClassification classification) {
        String detail = classification.changes().isEmpty()
                ? classification.severity().name()
                : formatFirstChange(classification.changes().getFirst());
        String summary = "Schema drift (" + classification.severity().name() + ") on " + monitorName + ": " + detail;
        return summary.length() <= 280 ? summary : summary.substring(0, 280);
    }

    private static String formatFirstChange(StructuralDiffItem item) {
        return item.changeType() + " at " + item.path();
    }
}
