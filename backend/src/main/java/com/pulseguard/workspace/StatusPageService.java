package com.pulseguard.workspace;

import com.pulseguard.checker.CheckRollupEntity;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class StatusPageService {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{1,46}[a-z0-9])?$");

    public record UpdateStatusPageRequest(String publicSlug, boolean enabled) {}

    public record PublicMonitorStatusDto(
            UUID id, String name, String roleLabel, String healthState, double uptimePct24h, Integer sslDaysRemaining) {}

    public record PublicStatusPageDto(
            String workspaceName, String publicSlug, String overallStatus, double overallUptimePct,
            Instant generatedAt, List<PublicMonitorStatusDto> monitors) {}

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceAccessService accessService;
    private final WorkspaceActivityService activityService;
    private final MonitorRepository monitorRepository;
    private final CheckRollupRepository rollupRepository;

    public StatusPageService(
            WorkspaceRepository workspaceRepository,
            WorkspaceAccessService accessService,
            WorkspaceActivityService activityService,
            MonitorRepository monitorRepository,
            CheckRollupRepository rollupRepository) {
        this.workspaceRepository = workspaceRepository;
        this.accessService = accessService;
        this.activityService = activityService;
        this.monitorRepository = monitorRepository;
        this.rollupRepository = rollupRepository;
    }

    @Transactional
    public UpdateStatusPageRequest updateSettings(UUID userId, UUID workspaceId, UpdateStatusPageRequest req) {
        var access = accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.OWNER);
        WorkspaceEntity ws = access.workspace();
        String slug = req.publicSlug() == null ? null : req.publicSlug().trim().toLowerCase(Locale.ROOT);
        if (slug != null && !slug.isBlank()) {
            if (!SLUG_PATTERN.matcher(slug).matches()) {
                throw new PulseGuardException(ErrorCode.VALIDATION_FAILED,
                        "Slug must be 3-48 lowercase alphanumeric characters or hyphens");
            }
            if (workspaceRepository.existsByPublicSlugIgnoreCaseAndIdNot(slug, ws.getId())) {
                throw new PulseGuardException(ErrorCode.CONFLICT, "This public status slug is already taken");
            }
            ws.setPublicSlug(slug);
        } else if (req.enabled()) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Public slug is required to enable status page");
        }
        ws.setStatusPageEnabled(req.enabled());
        workspaceRepository.save(ws);
        activityService.record(ws.getId(), userId, ActionType.STATUS_PAGE_UPDATED,
                req.enabled() ? ("Published status page /status/" + ws.getPublicSlug()) : "Disabled public status page");
        return new UpdateStatusPageRequest(ws.getPublicSlug(), ws.isStatusPageEnabled());
    }

    @Transactional(readOnly = true)
    public PublicStatusPageDto getPublicStatus(String slug) {
        if (slug == null || !SLUG_PATTERN.matcher(slug.trim().toLowerCase(Locale.ROOT)).matches()) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Public status page not found");
        }
        WorkspaceEntity ws = workspaceRepository
                .findFirstByPublicSlugIgnoreCaseAndStatusPageEnabledTrue(slug.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Public status page not found"));

        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
        List<MonitorEntity> monitors = monitorRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(ws.getId());
        long totalChecksAll = 0;
        long okChecksAll = 0;
        int downCount = 0;
        int degradedCount = 0;
        List<PublicMonitorStatusDto> rows = new java.util.ArrayList<>();

        for (MonitorEntity m : monitors) {
            if (m.getHealthState() == HealthState.CONFIRMED_DOWN) downCount++;
            else if (m.getHealthState() == HealthState.DEGRADED) degradedCount++;
            List<CheckRollupEntity> rollups = rollupRepository
                    .findByMonitorIdAndBucketHourGreaterThanEqualOrderByBucketHourAsc(m.getId(), since);
            long t = rollups.stream().mapToLong(CheckRollupEntity::getTotalChecks).sum();
            long ok = rollups.stream().mapToLong(CheckRollupEntity::getSuccessChecks).sum();
            totalChecksAll += t;
            okChecksAll += ok;
            double pct = t == 0 ? 100.0 : Math.round((ok * 10_000.0) / t) / 100.0;
            rows.add(new PublicMonitorStatusDto(m.getId(), m.getName(), m.getRoleLabel(), m.getHealthState().name(), pct, m.getSslDaysRemaining()));
        }

        String overall = downCount > 0 ? "MAJOR_OUTAGE" : (degradedCount > 0 ? "DEGRADED" : "OPERATIONAL");
        double overallPct = totalChecksAll == 0 ? 100.0 : Math.round((okChecksAll * 10_000.0) / totalChecksAll) / 100.0;
        return new PublicStatusPageDto(ws.getName(), ws.getPublicSlug(), overall, overallPct, Instant.now(), rows);
    }

    public String renderUptimeBadgeSvg(PublicStatusPageDto page) {
        String value = String.format(Locale.ROOT, "%.1f%% up", page.overallUptimePct());
        String color = "OPERATIONAL".equals(page.overallStatus()) ? "#16a34a"
                : ("DEGRADED".equals(page.overallStatus()) ? "#d97706" : "#dc2626");
        return """
                <svg xmlns="http://www.w3.org/2000/svg" width="154" height="20" role="img" aria-label="PulseGuard uptime">
                  <rect width="78" height="20" rx="3" fill="#18181b"/>
                  <rect x="78" width="76" height="20" rx="3" fill="%s"/>
                  <text x="39" y="14" fill="#fafafa" font-family="Verdana,sans-serif" font-size="11" text-anchor="middle">pulseguard</text>
                  <text x="116" y="14" fill="#ffffff" font-family="Verdana,sans-serif" font-size="11" font-weight="bold" text-anchor="middle">%s</text>
                </svg>
                """.formatted(color, value);
    }
}
