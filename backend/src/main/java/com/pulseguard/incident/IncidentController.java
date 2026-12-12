package com.pulseguard.incident;

import com.pulseguard.common.SecurityActor;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Exposes tenant-scoped incident listing, inspection, and resolution endpoints.
 */
@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private static final String UNKNOWN_MONITOR = "Unknown Monitor";

    private final IncidentService incidentService;
    private final MonitorRepository monitorRepository;

    public IncidentController(IncidentService incidentService, MonitorRepository monitorRepository) {
        this.incidentService = incidentService;
        this.monitorRepository = monitorRepository;
    }

    @GetMapping
    public List<IncidentSummaryDto> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(required = false) IncidentKind kind) {
        UUID userId = SecurityActor.currentUserId(jwt);
        List<IncidentEntity> incidents = incidentService.listForUser(userId, status, kind);
        if (incidents.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> monitorNames = monitorRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .collect(Collectors.toMap(MonitorEntity::getId, MonitorEntity::getName, (a, b) -> a));
        return incidents.stream()
                .map(i -> IncidentSummaryDto.from(i, monitorNames.getOrDefault(i.getMonitorId(), UNKNOWN_MONITOR)))
                .toList();
    }

    @GetMapping("/{id}")
    public IncidentDetailDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID userId = SecurityActor.currentUserId(jwt);
        IncidentEntity incident = incidentService.getOwnedIncident(userId, id);
        return IncidentDetailDto.from(incident, resolveMonitorName(userId, incident.getMonitorId()));
    }

    @PostMapping("/{id}/resolve")
    public IncidentDetailDto resolve(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ResolveIncidentRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        String note = request == null ? null : request.resolutionNote();
        IncidentEntity resolved = incidentService.resolveOwnedIncident(userId, id, note);
        return IncidentDetailDto.from(resolved, resolveMonitorName(userId, resolved.getMonitorId()));
    }

    private String resolveMonitorName(UUID userId, UUID monitorId) {
        return monitorRepository.findByIdAndUserId(monitorId, userId)
                .map(MonitorEntity::getName)
                .orElse(UNKNOWN_MONITOR);
    }

    public record ResolveIncidentRequest(@Size(max = 2000) String resolutionNote) {
    }

    public record IncidentSummaryDto(
            UUID id,
            UUID monitorId,
            String monitorName,
            IncidentKind kind,
            IncidentSeverity severity,
            IncidentStatus status,
            String summary,
            Instant openedAt,
            Instant resolvedAt
    ) {
        public static IncidentSummaryDto from(IncidentEntity e, String monitorName) {
            return new IncidentSummaryDto(
                    e.getId(), e.getMonitorId(), monitorName, e.getKind(),
                    e.getSeverity(), e.getStatus(), e.getSummary(), e.getOpenedAt(), e.getResolvedAt());
        }
    }

    public record IncidentDetailDto(
            UUID id,
            UUID monitorId,
            String monitorName,
            IncidentKind kind,
            IncidentSeverity severity,
            IncidentStatus status,
            String summary,
            JsonNode structuralDiff,
            JsonNode candidateSchemaAst,
            JsonNode aiExplanation,
            String resolutionNote,
            Instant openedAt,
            Instant resolvedAt,
            List<Object> similarIncidents,
            List<Object> deliveries
    ) {
        public static IncidentDetailDto from(IncidentEntity e, String monitorName) {
            return new IncidentDetailDto(
                    e.getId(), e.getMonitorId(), monitorName, e.getKind(),
                    e.getSeverity(), e.getStatus(), e.getSummary(),
                    e.getStructuralDiff(), e.getCandidateSchemaAst(), e.getAiExplanation(),
                    e.getResolutionNote(), e.getOpenedAt(), e.getResolvedAt(),
                    List.of(), List.of());
        }
    }
}
