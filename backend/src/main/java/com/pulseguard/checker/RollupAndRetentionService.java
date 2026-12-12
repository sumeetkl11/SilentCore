package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Aggregates hourly uptime and p95 latency rollups and purges raw check results older than 48 hours.
 */
@Service
public class RollupAndRetentionService {

    private static final long RETENTION_HOURS = 48L;

    private final CheckResultRepository checkResultRepository;
    private final CheckRollupRepository checkRollupRepository;
    private final Clock clock;

    @Autowired
    public RollupAndRetentionService(
            CheckResultRepository checkResultRepository,
            CheckRollupRepository checkRollupRepository) {
        this(checkResultRepository, checkRollupRepository, Clock.systemUTC());
    }

    RollupAndRetentionService(
            CheckResultRepository checkResultRepository,
            CheckRollupRepository checkRollupRepository,
            Clock clock) {
        this.checkResultRepository = checkResultRepository;
        this.checkRollupRepository = checkRollupRepository;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void runScheduledRollupAndPurge() {
        Instant currentHour = clock.instant().truncatedTo(ChronoUnit.HOURS);
        aggregateHour(currentHour.minus(1, ChronoUnit.HOURS));
        aggregateHour(currentHour);
        purgeExpiredChecks();
    }

    @Transactional
    public int aggregateHour(Instant bucketHour) {
        Instant hourStart = bucketHour.truncatedTo(ChronoUnit.HOURS);
        Instant hourEnd = hourStart.plus(1, ChronoUnit.HOURS);
        List<CheckResultEntity> checks = checkResultRepository
                .findByCheckedAtGreaterThanEqualAndCheckedAtLessThan(hourStart, hourEnd);
        if (checks.isEmpty()) {
            return 0;
        }

        Map<UUID, List<CheckResultEntity>> byMonitor = checks.stream()
                .collect(Collectors.groupingBy(CheckResultEntity::getMonitorId));

        for (var entry : byMonitor.entrySet()) {
            UUID monitorId = entry.getKey();
            List<CheckResultEntity> group = entry.getValue();
            int total = group.size();
            int success = (int) group.stream().filter(c -> c.getOutcome() == CheckOutcome.SUCCESS).count();
            int p95 = computeP95(group);

            CheckRollupEntity rollup = checkRollupRepository.findByMonitorIdAndBucketHour(monitorId, hourStart)
                    .map(existing -> {
                        existing.updateMetrics(total, success, p95);
                        return existing;
                    })
                    .orElseGet(() -> new CheckRollupEntity(monitorId, hourStart, total, success, p95));
            checkRollupRepository.save(rollup);
        }
        return byMonitor.size();
    }

    @Transactional
    public int purgeExpiredChecks() {
        return checkResultRepository.deleteOlderThan(clock.instant().minus(RETENTION_HOURS, ChronoUnit.HOURS));
    }

    private static int computeP95(List<CheckResultEntity> group) {
        int[] sorted = group.stream().mapToInt(CheckResultEntity::getLatencyMs).sorted().toArray();
        int idx = Math.clamp((int) Math.ceil(0.95 * sorted.length) - 1, 0, sorted.length - 1);
        return sorted[idx];
    }
}
