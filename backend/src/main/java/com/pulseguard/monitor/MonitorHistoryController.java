package com.pulseguard.monitor;

import com.pulseguard.checker.CheckEvents.CheckExecutionDto;
import com.pulseguard.checker.CheckEvents.CheckResultDto;
import com.pulseguard.checker.CheckEvents.CheckRollupDto;
import com.pulseguard.checker.CheckResultRepository;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.checker.JourneyStepRunner;
import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SecurityActor;
import com.pulseguard.monitor.MonitorDtos.MonitorDetailDto;
import com.pulseguard.monitor.MonitorEntity.JourneyStep;
import com.pulseguard.monitor.MonitorSlaService.SlaReportDto;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/monitors")
public class MonitorHistoryController {

    private final MonitorRepository monitorRepository;
    private final CheckResultRepository checkResultRepository;
    private final CheckRollupRepository checkRollupRepository;
    private final LeaseWorker leaseWorker;
    private final WorkspaceAccessService workspaceAccessService;
    private final MonitorSlaService monitorSlaService;
    private final JourneyStepRunner journeyStepRunner;

    public MonitorHistoryController(
            MonitorRepository monitorRepository,
            CheckResultRepository checkResultRepository,
            CheckRollupRepository checkRollupRepository,
            LeaseWorker leaseWorker,
            WorkspaceAccessService workspaceAccessService,
            MonitorSlaService monitorSlaService,
            JourneyStepRunner journeyStepRunner) {
        this.monitorRepository = monitorRepository;
        this.checkResultRepository = checkResultRepository;
        this.checkRollupRepository = checkRollupRepository;
        this.leaseWorker = leaseWorker;
        this.workspaceAccessService = workspaceAccessService;
        this.monitorSlaService = monitorSlaService;
        this.journeyStepRunner = journeyStepRunner;
    }

    @PostMapping("/{id}/check-now")
    public CheckExecutionDto checkNow(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        UUID userId = SecurityActor.currentUserId(jwt);
        requireMonitorRole(userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.EDITOR);
        return leaseWorker.checkNow(userId, id);
    }

    @GetMapping("/{id}/checks")
    public List<CheckResultDto> checks(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "50") int limit) {
        requireMonitorRole(SecurityActor.currentUserId(jwt), WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.VIEWER);
        int bounded = Math.clamp(limit, 1, 200);
        return checkResultRepository.findByMonitorIdOrderByCheckedAtDesc(id, PageRequest.of(0, bounded))
                .stream()
                .map(CheckResultDto::from)
                .toList();
    }

    @GetMapping("/{id}/rollups")
    public List<CheckRollupDto> rollups(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "168") int hours) {
        requireMonitorRole(SecurityActor.currentUserId(jwt), WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.VIEWER);
        int bounded = Math.clamp(hours, 1, 720);
        Instant since = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(bounded, ChronoUnit.HOURS);
        return checkRollupRepository
                .findByMonitorIdAndBucketHourGreaterThanEqualOrderByBucketHourAsc(id, since)
                .stream()
                .map(CheckRollupDto::from)
                .toList();
    }

    @GetMapping("/{id}/sla")
    public SlaReportDto sla(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "7") int days) {
        MonitorEntity monitor = requireMonitorRole(
                SecurityActor.currentUserId(jwt), WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.VIEWER);
        return monitorSlaService.computeReport(monitor, days);
    }

    @PutMapping("/{id}/journey")
    public MonitorDetailDto updateJourney(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id,
            @RequestBody List<JourneyStep> steps) {
        MonitorEntity monitor = requireMonitorRole(
                SecurityActor.currentUserId(jwt), WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.EDITOR);
        monitor.setJourneySteps(journeyStepRunner.validateSteps(steps));
        monitor.setUpdatedAt(Instant.now());
        return MonitorDetailDto.from(monitorRepository.save(monitor));
    }

    private MonitorEntity requireMonitorRole(UUID userId, UUID workspaceId, UUID monitorId, WorkspaceRole minRole) {
        MonitorEntity m = monitorRepository.findById(monitorId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));
        if (workspaceId != null && !workspaceId.equals(m.getWorkspaceId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
        }
        if (m.getWorkspaceId() != null) {
            workspaceAccessService.requireResourceRole(userId, m.getWorkspaceId(), minRole);
        } else if (!userId.equals(m.getUserId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
        }
        return m;
    }
}
