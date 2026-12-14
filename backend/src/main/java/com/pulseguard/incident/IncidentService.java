package com.pulseguard.incident;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Service
public class IncidentService {

    private static final EnumSet<IncidentStatus> ACTIVE_STATUSES =
            EnumSet.of(IncidentStatus.OPEN, IncidentStatus.ACKNOWLEDGED);
    private static final int MIN_SUMMARY_LEN = 5;
    private static final int MAX_SUMMARY_LEN = 280;
    private static final int MAX_RESOLUTION_NOTE_LEN = 2000;

    private final IncidentRepository incidentRepository;
    private final MonitorRepository monitorRepository;
    private final WorkspaceAccessService workspaceAccessService;

    public IncidentService(IncidentRepository incidentRepository) {
        this(incidentRepository, null, null);
    }

    @Autowired
    public IncidentService(
            IncidentRepository incidentRepository,
            MonitorRepository monitorRepository,
            WorkspaceAccessService workspaceAccessService) {
        this.incidentRepository = incidentRepository;
        this.monitorRepository = monitorRepository;
        this.workspaceAccessService = workspaceAccessService;
    }

    @Transactional
    public IncidentEntity openOrUpdateActiveIncident(
            UUID monitorId,
            UUID userId,
            IncidentKind kind,
            IncidentSeverity severity,
            String summary) {
        return openOrUpdateActiveIncident(monitorId, userId, kind, severity, summary, null, null);
    }

    @Transactional
    public IncidentEntity openOrUpdateActiveIncident(
            UUID monitorId,
            UUID userId,
            IncidentKind kind,
            IncidentSeverity severity,
            String summary,
            JsonNode structuralDiff,
            JsonNode candidateSchemaAst) {
        requireArg(monitorId, "monitorId");
        requireArg(userId, "userId");
        requireArg(kind, "kind");
        requireArg(severity, "severity");
        String normalizedSummary = normalizeSummary(summary);

        IncidentEntity active = incidentRepository
                .findFirstByMonitorIdAndKindAndStatusInOrderByOpenedAtDesc(monitorId, kind, ACTIVE_STATUSES)
                .orElse(null);

        if (active != null) {
            active.updateActiveDetails(severity, normalizedSummary, structuralDiff, candidateSchemaAst);
            return incidentRepository.save(active);
        }

        UUID workspaceId = monitorRepository == null ? null : monitorRepository.findById(monitorId)
                .map(MonitorEntity::getWorkspaceId)
                .orElse(null);
        IncidentEntity created = new IncidentEntity(
                monitorId,
                userId,
                kind,
                severity,
                normalizedSummary,
                structuralDiff,
                candidateSchemaAst,
                IncidentStatus.OPEN,
                null,
                nowMicros(),
                null);
        created.setWorkspaceId(workspaceId);
        return incidentRepository.save(created);
    }

    @Transactional
    public List<IncidentEntity> resolveOpenIncidentsForMonitor(UUID monitorId, IncidentKind kind, String note) {
        requireArg(monitorId, "monitorId");
        requireArg(kind, "kind");
        String normalizedNote = normalizeResolutionNote(note);

        List<IncidentEntity> activeIncidents =
                incidentRepository.findByMonitorIdAndKindAndStatusIn(monitorId, kind, ACTIVE_STATUSES);
        if (activeIncidents.isEmpty()) {
            return List.of();
        }
        Instant now = nowMicros();
        for (IncidentEntity incident : activeIncidents) {
            incident.resolve(normalizedNote, now);
        }
        return incidentRepository.saveAll(activeIncidents);
    }

    @Transactional(readOnly = true)
    public List<IncidentEntity> listForUser(UUID userId, IncidentStatus status, IncidentKind kind) {
        requireArg(userId, "userId");
        return queryByUser(userId, status, kind);
    }

    @Transactional
    public List<IncidentEntity> listForWorkspace(UUID userId, UUID workspaceId, IncidentStatus status, IncidentKind kind) {
        requireArg(userId, "userId");
        if (workspaceId == null && workspaceAccessService == null) {
            return queryByUser(userId, status, kind);
        }
        var access = workspaceAccessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.VIEWER);
        UUID wsId = access.workspaceId();
        List<IncidentEntity> rows = queryByWorkspace(wsId, status, kind);
        if (rows.isEmpty() && access.workspace().isPersonal()) {
            return queryByUser(userId, status, kind).stream()
                    .filter(i -> i.getWorkspaceId() == null)
                    .toList();
        }
        return rows;
    }

    private List<IncidentEntity> queryByWorkspace(UUID wsId, IncidentStatus status, IncidentKind kind) {
        if (status != null && kind != null) return incidentRepository.findByWorkspaceIdAndStatusAndKindOrderByOpenedAtDesc(wsId, status, kind);
        if (status != null) return incidentRepository.findByWorkspaceIdAndStatusOrderByOpenedAtDesc(wsId, status);
        if (kind != null) return incidentRepository.findByWorkspaceIdAndKindOrderByOpenedAtDesc(wsId, kind);
        return incidentRepository.findByWorkspaceIdOrderByOpenedAtDesc(wsId);
    }

    private List<IncidentEntity> queryByUser(UUID userId, IncidentStatus status, IncidentKind kind) {
        if (status != null && kind != null) return incidentRepository.findByUserIdAndStatusAndKindOrderByOpenedAtDesc(userId, status, kind);
        if (status != null) return incidentRepository.findByUserIdAndStatusOrderByOpenedAtDesc(userId, status);
        if (kind != null) return incidentRepository.findByUserIdAndKindOrderByOpenedAtDesc(userId, kind);
        return incidentRepository.findByUserIdOrderByOpenedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public IncidentEntity getOwnedIncident(UUID userId, UUID incidentId) {
        return getWorkspaceIncident(userId, null, incidentId);
    }

    @Transactional(readOnly = true)
    public IncidentEntity getWorkspaceIncident(UUID userId, UUID workspaceId, UUID incidentId) {
        requireArg(userId, "userId");
        requireArg(incidentId, "incidentId");
        IncidentEntity incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Incident not found"));
        authorizeIncidentAccess(userId, workspaceId, incident, WorkspaceRole.VIEWER);
        return incident;
    }

    @Transactional
    public IncidentEntity resolveOwnedIncident(UUID userId, UUID incidentId, String note) {
        return resolveWorkspaceIncident(userId, null, incidentId, note);
    }

    @Transactional
    public IncidentEntity resolveWorkspaceIncident(UUID userId, UUID workspaceId, UUID incidentId, String note) {
        requireArg(userId, "userId");
        requireArg(incidentId, "incidentId");
        String normalizedNote = normalizeResolutionNote(note);

        IncidentEntity incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Incident not found"));
        authorizeIncidentAccess(userId, workspaceId, incident, WorkspaceRole.EDITOR);
        incident.resolve(normalizedNote, nowMicros());
        return incidentRepository.save(incident);
    }

    private void authorizeIncidentAccess(UUID userId, UUID workspaceId, IncidentEntity incident, WorkspaceRole minRole) {
        if (workspaceId != null) {
            if (!workspaceId.equals(incident.getWorkspaceId())) {
                throw new PulseGuardException(ErrorCode.NOT_FOUND, "Incident not found");
            }
            workspaceAccessService.requireResourceRole(userId, workspaceId, minRole);
            return;
        }
        if (incident.getWorkspaceId() != null && workspaceAccessService != null) {
            workspaceAccessService.requireResourceRole(userId, incident.getWorkspaceId(), minRole);
            return;
        }
        if (!userId.equals(incident.getUserId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Incident not found");
        }
    }

    private static Instant nowMicros() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static void requireArg(Object value, String fieldName) {
        if (value == null) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, fieldName + " must not be null");
        }
    }

    private static String normalizeSummary(String summary) {
        String trimmed = summary == null ? "" : summary.trim();
        if (trimmed.length() < MIN_SUMMARY_LEN || trimmed.length() > MAX_SUMMARY_LEN) {
            throw new PulseGuardException(
                    ErrorCode.VALIDATION_FAILED,
                    "Incident summary must be between 5 and 280 characters");
        }
        return trimmed;
    }

    private static String normalizeResolutionNote(String note) {
        if (note == null) {
            return null;
        }
        String trimmed = note.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_RESOLUTION_NOTE_LEN) {
            throw new PulseGuardException(
                    ErrorCode.VALIDATION_FAILED,
                    "Resolution note must not exceed 2000 characters");
        }
        return trimmed;
    }
}
