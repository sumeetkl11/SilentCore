package com.pulseguard.drift;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SecurityActor;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Promotes a drift incident's candidate schema AST to the monitor's active baseline.
 */
@RestController
@RequestMapping("/api/v1/monitors")
public class BaselineController {

    private static final int PROMOTED_SAMPLE_COUNT = 5;

    private final MonitorRepository monitorRepository;
    private final SchemaBaselineRepository baselineRepository;
    private final SchemaInferer schemaInferer;
    private final IncidentService incidentService;
    private final JsonMapper jsonMapper;

    public BaselineController(
            MonitorRepository monitorRepository,
            SchemaBaselineRepository baselineRepository,
            SchemaInferer schemaInferer,
            IncidentService incidentService,
            JsonMapper jsonMapper) {
        this.monitorRepository = monitorRepository;
        this.baselineRepository = baselineRepository;
        this.schemaInferer = schemaInferer;
        this.incidentService = incidentService;
        this.jsonMapper = jsonMapper;
    }

    @PostMapping("/{monitorId}/baseline/accept")
    @Transactional
    public SchemaBaselineDto accept(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID monitorId,
            @Valid @RequestBody AcceptBaselineRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        monitorRepository.findByIdAndUserId(monitorId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));

        IncidentEntity incident = incidentService.getOwnedIncident(userId, request.incidentId());
        if (!monitorId.equals(incident.getMonitorId())) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Incident does not belong to monitor");
        }
        if (incident.getCandidateSchemaAst() == null || incident.getCandidateSchemaAst().isNull()) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Incident has no candidate schema AST");
        }

        SchemaAstNode candidateAst;
        try {
            candidateAst = jsonMapper.treeToValue(incident.getCandidateSchemaAst(), SchemaAstNode.class);
        } catch (RuntimeException ex) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Invalid candidate schema AST", ex);
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        int nextVersion = baselineRepository.findTopByMonitorIdOrderByVersionDesc(monitorId)
                .map(b -> b.getVersion() + 1)
                .orElse(1);
        baselineRepository.deactivateActiveForMonitor(monitorId, now);

        SchemaBaselineEntity promoted = baselineRepository.save(new SchemaBaselineEntity(
                monitorId, nextVersion, PROMOTED_SAMPLE_COUNT, candidateAst,
                schemaInferer.fingerprintSha256(candidateAst), true, now));
        incidentService.resolveOwnedIncident(userId, incident.getId(), "Accepted candidate schema as baseline v" + nextVersion);
        return SchemaBaselineDto.from(promoted);
    }

    public record AcceptBaselineRequest(@NotNull UUID incidentId) {
    }

    public record SchemaBaselineDto(
            UUID id,
            UUID monitorId,
            int version,
            int sampleCount,
            String fingerprintSha256,
            boolean active,
            Instant updatedAt
    ) {
        public static SchemaBaselineDto from(SchemaBaselineEntity entity) {
            return new SchemaBaselineDto(
                    entity.getId(), entity.getMonitorId(), entity.getVersion(),
                    entity.getSampleCount(), entity.getFingerprintSha256(),
                    entity.isActive(), entity.getUpdatedAt());
        }
    }
}
