package com.pulseguard.ai;

import com.pulseguard.checker.CheckResultEntity;
import com.pulseguard.checker.CheckResultRepository;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.SecurityActor;
import com.pulseguard.incident.IncidentEntity;
import com.pulseguard.incident.IncidentService;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceActivityService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents")
public class PostMortemController {

    public record PostMortemDto(UUID incidentId, String markdown, boolean aiGenerated, Instant generatedAt) {}

    private static final String SYSTEM_PROMPT = """
            You write concise SRE incident post-mortems in Markdown for SilentCore.
            Use ONLY facts present in the untrusted JSON input. Never invent logs, URLs, credentials, or timestamps.
            Output clean Markdown with sections: ## Summary, ## Timeline, ## Root Cause Analysis, ## Corrective Actions.
            """;

    private final IncidentService incidentService;
    private final MonitorRepository monitorRepository;
    private final CheckResultRepository checkResultRepository;
    private final UserApiKeyService userApiKeyService;
    private final GeminiClientAdapter geminiClient;
    private final JsonMapper jsonMapper;
    private final ObjectProvider<WorkspaceActivityService> activityProvider;

    public PostMortemController(
            IncidentService incidentService,
            MonitorRepository monitorRepository,
            CheckResultRepository checkResultRepository,
            UserApiKeyService userApiKeyService,
            GeminiClientAdapter geminiClient,
            JsonMapper jsonMapper,
            ObjectProvider<WorkspaceActivityService> activityProvider) {
        this.incidentService = incidentService;
        this.monitorRepository = monitorRepository;
        this.checkResultRepository = checkResultRepository;
        this.userApiKeyService = userApiKeyService;
        this.geminiClient = geminiClient;
        this.jsonMapper = jsonMapper;
        this.activityProvider = activityProvider;
    }

    @PostMapping("/{id}/postmortem")
    public PostMortemDto generate(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        UUID userId = SecurityActor.currentUserId(jwt);
        IncidentEntity incident = incidentService.getWorkspaceIncident(
                userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id);
        MonitorEntity monitor = monitorRepository.findById(incident.getMonitorId()).orElse(null);
        List<CheckResultEntity> recent = checkResultRepository
                .findByMonitorIdOrderByCheckedAtDesc(incident.getMonitorId(), PageRequest.of(0, 8));

        String fallbackMd = buildDeterministicMarkdown(incident, monitor, recent);
        String userKey = userApiKeyService.resolveDecryptedKey(userId).orElse(null);
        boolean aiGenerated = false;
        String markdown = fallbackMd;

        if ((userKey != null && !userKey.isBlank()) || geminiClient.isEnabled()) {
            try {
                String safeJson = jsonMapper.writeValueAsString(Map.of(
                        "monitorName", monitor == null ? "Unknown" : monitor.getName(),
                        "kind", incident.getKind().name(),
                        "severity", incident.getSeverity().name(),
                        "status", incident.getStatus().name(),
                        "summary", incident.getSummary(),
                        "openedAt", incident.getOpenedAt(),
                        "resolvedAt", incident.getResolvedAt() == null ? "OPEN" : incident.getResolvedAt(),
                        "resolutionNote", incident.getResolutionNote() == null ? "" : incident.getResolutionNote(),
                        "structuralDiff", incident.getStructuralDiff() == null ? Map.of() : incident.getStructuralDiff(),
                        "recentChecks", recent.stream().map(c -> Map.of(
                                "checkedAt", c.getCheckedAt(), "outcome", c.getOutcome().name(),
                                "latencyMs", c.getLatencyMs(), "region", c.getProbeRegion())).toList()));
                markdown = geminiClient.generateAssistantReply(SYSTEM_PROMPT, safeJson, userKey).answer();
                aiGenerated = true;
            } catch (RuntimeException ignored) {
                markdown = fallbackMd;
            }
        }
        activityProvider.ifAvailable(svc -> svc.record(
                incident.getWorkspaceId(), userId, ActionType.POSTMORTEM_GENERATED,
                "Generated post-mortem for " + incident.getSummary()));
        return new PostMortemDto(incident.getId(), markdown, aiGenerated, Instant.now());
    }

    private static String buildDeterministicMarkdown(
            IncidentEntity inc, MonitorEntity monitor, List<CheckResultEntity> recent) {
        String dur = inc.getResolvedAt() != null
                ? Duration.between(inc.getOpenedAt(), inc.getResolvedAt()).toMinutes() + " min" : "Ongoing";
        StringBuilder sb = new StringBuilder();
        sb.append("# Incident Post-Mortem: ").append(inc.getSummary()).append("\n\n");
        sb.append("- **Service:** ").append(monitor != null ? monitor.getName() : inc.getMonitorId()).append("\n");
        sb.append("- **Kind / Severity:** ").append(inc.getKind()).append(" / ").append(inc.getSeverity()).append("\n");
        sb.append("- **Duration:** ").append(dur).append(" (Opened `").append(inc.getOpenedAt()).append("`)\n\n");
        sb.append("## Resolution\n").append(inc.getResolutionNote() != null ? inc.getResolutionNote() : "Pending operator resolution note.").append("\n\n");
        JsonNode changes = inc.getStructuralDiff() == null ? null : inc.getStructuralDiff().get("changes");
        if (changes != null && changes.isArray() && !changes.isEmpty()) {
            sb.append("## Structural Schema Changes\n");
            for (JsonNode c : changes) {
                sb.append("- `").append(c.path("path").asString("")).append("`: ").append(c.path("changeType").asString("")).append("\n");
            }
            sb.append("\n");
        }
        sb.append("## Recent Probe Telemetry\n");
        for (CheckResultEntity c : recent) {
            sb.append("- `").append(c.getCheckedAt()).append("` [").append(c.getProbeRegion()).append("] ")
                    .append(c.getOutcome()).append(" (").append(c.getLatencyMs()).append("ms)\n");
        }
        return sb.toString();
    }
}
