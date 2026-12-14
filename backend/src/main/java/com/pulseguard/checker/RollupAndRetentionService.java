package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultRepository.HourlyRollupRow;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Aggregates hourly uptime and p95 latency rollups in SQL and purges raw check results older than 48 hours.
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
        List<HourlyRollupRow> rows = checkResultRepository.aggregateHourBucket(hourStart, hourEnd);
        if (rows.isEmpty()) {
            return 0;
        }
        for (HourlyRollupRow row : rows) {
            UUID monitorId = toUuid(row.getMonitorId());
            int total = (int) Math.min(Integer.MAX_VALUE, row.getTotalChecks());
            int success = (int) Math.min(Integer.MAX_VALUE, row.getSuccessChecks());
            int p95 = row.getP95LatencyMs();

            CheckRollupEntity rollup = checkRollupRepository.findByMonitorIdAndBucketHour(monitorId, hourStart)
                    .map(existing -> {
                        existing.updateMetrics(total, success, p95);
                        return existing;
                    })
                    .orElseGet(() -> new CheckRollupEntity(monitorId, hourStart, total, success, p95));
            checkRollupRepository.save(rollup);
        }
        return rows.size();
    }

    @Transactional
    public int purgeExpiredChecks() {
        return checkResultRepository.deleteOlderThan(clock.instant().minus(RETENTION_HOURS, ChronoUnit.HOURS));
    }

    private static UUID toUuid(Object raw) {
        if (raw instanceof UUID uuid) {
            return uuid;
        }
        if (raw instanceof byte[] bytes && bytes.length == 16) {
            ByteBuffer bb = ByteBuffer.wrap(bytes);
            return new UUID(bb.getLong(), bb.getLong());
        }
        return UUID.fromString(String.valueOf(raw));
    }
}
