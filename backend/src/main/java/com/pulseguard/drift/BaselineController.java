package com.pulseguard.drift;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SecurityActor;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceActivityService;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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
    private final WorkspaceAccessService workspaceAccessService;
    private final WorkspaceActivityService activityService;

    public BaselineController(
            MonitorRepository monitorRepository,
            SchemaBaselineRepository baselineRepository,
            SchemaInferer schemaInferer,
            IncidentService incidentService,
            JsonMapper jsonMapper,
            WorkspaceAccessService workspaceAccessService,
            WorkspaceActivityService activityService) {
        this.monitorRepository = monitorRepository;
        this.baselineRepository = baselineRepository;
        this.schemaInferer = schemaInferer;
        this.incidentService = incidentService;
        this.jsonMapper = jsonMapper;
        this.workspaceAccessService = workspaceAccessService;
        this.activityService = activityService;
    }

    @PostMapping("/{monitorId}/baseline/accept")
    @Transactional
    public SchemaBaselineDto accept(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID monitorId,
            @Valid @RequestBody AcceptBaselineRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        UUID wsId = WorkspaceAccessService.parseWorkspaceHeader(wsHeader);
        MonitorEntity monitor = monitorRepository.findById(monitorId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));
        if (wsId != null && !wsId.equals(monitor.getWorkspaceId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
        }
        if (monitor.getWorkspaceId() != null) {
            workspaceAccessService.requireResourceRole(userId, monitor.getWorkspaceId(), WorkspaceRole.EDITOR);
        } else if (!userId.equals(monitor.getUserId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
        }

        IncidentEntity incident = incidentService.getWorkspaceIncident(userId, wsId, request.incidentId());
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
        incidentService.resolveWorkspaceIncident(userId, wsId, incident.getId(), "Accepted candidate schema as baseline v" + nextVersion);
        activityService.record(monitor.getWorkspaceId(), userId, ActionType.BASELINE_PROMOTED,
                "Promoted baseline v" + nextVersion + " on " + monitor.getName());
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
