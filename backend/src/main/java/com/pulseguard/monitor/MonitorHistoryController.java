package com.pulseguard.monitor;

import com.pulseguard.checker.CheckEvents.CheckExecutionDto;
import com.pulseguard.checker.CheckEvents.CheckResultDto;
import com.pulseguard.checker.CheckEvents.CheckRollupDto;
import com.pulseguard.checker.CheckResultRepository;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SecurityActor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    public MonitorHistoryController(
            MonitorRepository monitorRepository,
            CheckResultRepository checkResultRepository,
            CheckRollupRepository checkRollupRepository,
            LeaseWorker leaseWorker) {
        this.monitorRepository = monitorRepository;
        this.checkResultRepository = checkResultRepository;
        this.checkRollupRepository = checkRollupRepository;
        this.leaseWorker = leaseWorker;
    }

    @PostMapping("/{id}/check-now")
    public CheckExecutionDto checkNow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return leaseWorker.checkNow(SecurityActor.currentUserId(jwt), id);
    }

    @GetMapping("/{id}/checks")
    public List<CheckResultDto> checks(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "50") int limit) {
        requireOwnedMonitor(SecurityActor.currentUserId(jwt), id);
        int bounded = Math.clamp(limit, 1, 200);
        return checkResultRepository.findByMonitorIdOrderByCheckedAtDesc(id, PageRequest.of(0, bounded))
                .stream()
                .map(CheckResultDto::from)
                .toList();
    }

    @GetMapping("/{id}/rollups")
    public List<CheckRollupDto> rollups(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "168") int hours) {
        requireOwnedMonitor(SecurityActor.currentUserId(jwt), id);
        int bounded = Math.clamp(hours, 1, 720);
        Instant since = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(bounded, ChronoUnit.HOURS);
        return checkRollupRepository
                .findByMonitorIdAndBucketHourGreaterThanEqualOrderByBucketHourAsc(id, since)
                .stream()
                .map(CheckRollupDto::from)
                .toList();
    }

    private void requireOwnedMonitor(UUID userId, UUID monitorId) {
        monitorRepository.findByIdAndUserId(monitorId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));
    }
}
