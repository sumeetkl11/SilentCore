package com.pulseguard.incident;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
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

    public IncidentService(IncidentRepository incidentRepository) {
        this.incidentRepository = incidentRepository;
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
        if (status != null && kind != null) {
            return incidentRepository.findByUserIdAndStatusAndKindOrderByOpenedAtDesc(userId, status, kind);
        }
        if (status != null) {
            return incidentRepository.findByUserIdAndStatusOrderByOpenedAtDesc(userId, status);
        }
        if (kind != null) {
            return incidentRepository.findByUserIdAndKindOrderByOpenedAtDesc(userId, kind);
        }
        return incidentRepository.findByUserIdOrderByOpenedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public IncidentEntity getOwnedIncident(UUID userId, UUID incidentId) {
        requireArg(userId, "userId");
        requireArg(incidentId, "incidentId");
        return incidentRepository.findByIdAndUserId(incidentId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Incident not found"));
    }

    @Transactional
    public IncidentEntity resolveOwnedIncident(UUID userId, UUID incidentId, String note) {
        requireArg(userId, "userId");
        requireArg(incidentId, "incidentId");
        String normalizedNote = normalizeResolutionNote(note);

        IncidentEntity incident = incidentRepository.findByIdAndUserId(incidentId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Incident not found"));
        incident.resolve(normalizedNote, nowMicros());
        return incidentRepository.save(incident);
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
