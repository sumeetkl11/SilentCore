package com.pulseguard.incident;

import com.pulseguard.ai.AiDtos.SimilarIncidentDto;
import com.pulseguard.ai.IncidentMemoryService;
import com.pulseguard.alert.AlertChannelEntity;
import com.pulseguard.alert.AlertChannelEntity.ChannelType;
import com.pulseguard.alert.AlertChannelRepository;
import com.pulseguard.alert.AlertDeliveryEntity;
import com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus;
import com.pulseguard.alert.AlertDeliveryRepository;
import com.pulseguard.common.SecurityActor;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceActivityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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

    private static final Logger log = LoggerFactory.getLogger(IncidentController.class);
    private static final String UNKNOWN_MONITOR = "Unknown Monitor";

    private final IncidentService incidentService;
    private final MonitorRepository monitorRepository;
    private final ObjectProvider<IncidentMemoryService> memoryServiceProvider;
    private final ObjectProvider<AlertDeliveryRepository> deliveryRepositoryProvider;
    private final ObjectProvider<AlertChannelRepository> channelRepositoryProvider;
    private final ObjectProvider<WorkspaceActivityService> activityServiceProvider;

    @Autowired
    public IncidentController(
            IncidentService incidentService,
            MonitorRepository monitorRepository,
            ObjectProvider<IncidentMemoryService> memoryServiceProvider,
            ObjectProvider<AlertDeliveryRepository> deliveryRepositoryProvider,
            ObjectProvider<AlertChannelRepository> channelRepositoryProvider,
            ObjectProvider<WorkspaceActivityService> activityServiceProvider) {
        this.incidentService = incidentService;
        this.monitorRepository = monitorRepository;
        this.memoryServiceProvider = memoryServiceProvider;
        this.deliveryRepositoryProvider = deliveryRepositoryProvider;
        this.channelRepositoryProvider = channelRepositoryProvider;
        this.activityServiceProvider = activityServiceProvider;
    }

    @GetMapping
    public List<IncidentSummaryDto> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(required = false) IncidentKind kind) {
        UUID userId = SecurityActor.currentUserId(jwt);
        UUID wsId = WorkspaceAccessService.parseWorkspaceHeader(wsHeader);
        List<IncidentEntity> incidents = incidentService.listForWorkspace(userId, wsId, status, kind);
        if (incidents.isEmpty()) return List.of();
        List<MonitorEntity> monitors = wsId != null
                ? monitorRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(wsId)
                : monitorRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        Map<UUID, String> monitorNames = monitors.stream()
                .collect(Collectors.toMap(MonitorEntity::getId, MonitorEntity::getName, (a, b) -> a));
        return incidents.stream()
                .map(i -> IncidentSummaryDto.from(i, monitorNames.getOrDefault(i.getMonitorId(), UNKNOWN_MONITOR)))
                .toList();
    }

    @GetMapping("/{id}")
    public IncidentDetailDto get(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        UUID userId = SecurityActor.currentUserId(jwt);
        IncidentEntity incident = incidentService.getWorkspaceIncident(userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id);
        return buildDetailDto(userId, incident);
    }

    @PostMapping("/{id}/resolve")
    public IncidentDetailDto resolve(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ResolveIncidentRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        String note = request == null ? null : request.resolutionNote();
        IncidentEntity resolved = incidentService.resolveWorkspaceIncident(
                userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, note);
        activityServiceProvider.ifAvailable(svc -> svc.record(
                resolved.getWorkspaceId(), userId, ActionType.INCIDENT_RESOLVED, "Resolved incident: " + resolved.getSummary()));
        memoryServiceProvider.ifAvailable(svc -> {
            try { svc.embedResolvedIncident(resolved); }
            catch (RuntimeException ex) { log.warn("Fail-open incident memory embedding skipped for {}", resolved.getId(), ex); }
        });
        return buildDetailDto(userId, resolved);
    }

    private IncidentDetailDto buildDetailDto(UUID userId, IncidentEntity incident) {
        String monitorName = resolveMonitorName(userId, incident.getMonitorId());
        List<SimilarIncidentDto> similar = loadSimilarIncidents(userId, incident);
        List<IncidentDeliveryDto> deliveries = loadDeliveries(userId, incident);
        return IncidentDetailDto.from(incident, monitorName, similar, deliveries);
    }

    private List<SimilarIncidentDto> loadSimilarIncidents(UUID userId, IncidentEntity incident) {
        IncidentMemoryService memoryService = memoryServiceProvider.getIfAvailable();
        if (memoryService == null) {
            return List.of();
        }
        try {
            return memoryService.findSimilarIncidents(userId, incident);
        } catch (RuntimeException ex) {
            log.warn("Fail-open similar incident lookup skipped for {}", incident.getId(), ex);
            return List.of();
        }
    }

    private List<IncidentDeliveryDto> loadDeliveries(UUID userId, IncidentEntity incident) {
        AlertDeliveryRepository deliveryRepo = deliveryRepositoryProvider.getIfAvailable();
        AlertChannelRepository channelRepo = channelRepositoryProvider.getIfAvailable();
        if (deliveryRepo == null || channelRepo == null) {
            return List.of();
        }
        List<AlertDeliveryEntity> rows = deliveryRepo.findByIncidentIdOrderByAttemptedAtDesc(incident.getId());
        if (rows.isEmpty()) {
            return List.of();
        }
        List<AlertChannelEntity> channelRows = incident.getWorkspaceId() != null
                ? channelRepo.findByWorkspaceIdOrderByCreatedAtDesc(incident.getWorkspaceId())
                : channelRepo.findByUserIdOrderByCreatedAtDesc(userId);
        Map<UUID, AlertChannelEntity> channels = channelRows.stream()
                .collect(Collectors.toMap(AlertChannelEntity::getId, ch -> ch, (a, b) -> a));
        return rows.stream().map(d -> {
            AlertChannelEntity ch = channels.get(d.getAlertChannelId());
            ChannelType type = ch != null ? ch.getChannelType() : ChannelType.WEBHOOK;
            String preview = ch != null ? maskDestination(type, ch.getDestination()) : "removed-channel";
            return new IncidentDeliveryDto(d.getId(), type, preview, d.getDeliveryStatus(), d.getDetail(), d.getAttemptedAt());
        }).toList();
    }

    private static String maskDestination(ChannelType type, String dest) {
        if (dest == null || dest.isBlank()) return "***";
        if (type == ChannelType.RESEND_EMAIL) {
            int at = dest.indexOf('@');
            return at > 1 ? dest.charAt(0) + "***" + dest.substring(at) : "***";
        }
        int slash = dest.indexOf('/', 8);
        return slash > 0 ? dest.substring(0, slash) + "/..." : dest;
    }

    private String resolveMonitorName(UUID userId, UUID monitorId) {
        return monitorRepository.findById(monitorId)
                .map(MonitorEntity::getName)
                .orElse(UNKNOWN_MONITOR);
    }

    public record ResolveIncidentRequest(@Size(max = 2000) String resolutionNote) {
    }

    public record IncidentDeliveryDto(
            UUID id,
            ChannelType channelType,
            String destinationPreview,
            DeliveryStatus deliveryStatus,
            String detail,
            Instant attemptedAt
    ) {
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
            List<SimilarIncidentDto> similarIncidents,
            List<IncidentDeliveryDto> deliveries
    ) {
        public static IncidentDetailDto from(
                IncidentEntity e,
                String monitorName,
                List<SimilarIncidentDto> similarIncidents,
                List<IncidentDeliveryDto> deliveries) {
            return new IncidentDetailDto(
                    e.getId(), e.getMonitorId(), monitorName, e.getKind(),
                    e.getSeverity(), e.getStatus(), e.getSummary(),
                    e.getStructuralDiff(), e.getCandidateSchemaAst(), e.getAiExplanation(),
                    e.getResolutionNote(), e.getOpenedAt(), e.getResolvedAt(),
                    similarIncidents == null ? List.of() : similarIncidents,
                    deliveries == null ? List.of() : deliveries);
        }
    }
}
