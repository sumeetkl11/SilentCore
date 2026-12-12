package com.pulseguard.checker;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CheckRollupRepository extends JpaRepository<CheckRollupEntity, Long> {

    Optional<CheckRollupEntity> findByMonitorIdAndBucketHour(UUID monitorId, Instant bucketHour);

    List<CheckRollupEntity> findByMonitorIdAndBucketHourGreaterThanEqualOrderByBucketHourAsc(
            UUID monitorId,
            Instant since);
}
