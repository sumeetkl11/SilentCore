package com.pulseguard.checker;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface CheckResultRepository extends JpaRepository<CheckResultEntity, Long> {

    interface HourlyRollupRow {
        Object getMonitorId();
        long getTotalChecks();
        long getSuccessChecks();
        int getP95LatencyMs();
    }

    List<CheckResultEntity> findByMonitorIdOrderByCheckedAtDesc(UUID monitorId, Pageable pageable);

    @Query(value = """
            SELECT monitor_id AS monitorId,
                   COUNT(*) AS totalChecks,
                   SUM(CASE WHEN outcome = 'SUCCESS' THEN 1 ELSE 0 END) AS successChecks,
                   CAST(PERCENTILE_DISC(0.95) WITHIN GROUP (ORDER BY latency_ms) AS INTEGER) AS p95LatencyMs
            FROM check_results
            WHERE checked_at >= :startInclusive AND checked_at < :endExclusive
            GROUP BY monitor_id
            """, nativeQuery = true)
    List<HourlyRollupRow> aggregateHourBucket(
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from CheckResultEntity c where c.checkedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
