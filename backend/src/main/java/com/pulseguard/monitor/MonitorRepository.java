package com.pulseguard.monitor;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MonitorRepository extends JpaRepository<MonitorEntity, UUID> {

    long countByUserId(UUID userId);

    long countByUserIdAndPausedFalse(UUID userId);

    List<MonitorEntity> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<MonitorEntity> findByIdAndUserId(UUID id, UUID userId);

    @Query(value = """
            SELECT * FROM monitors
            WHERE paused = false
              AND next_check_at <= :now
              AND (lease_until IS NULL OR lease_until < :now)
            ORDER BY next_check_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<MonitorEntity> leaseDueMonitors(@Param("now") Instant now, @Param("batchSize") int batchSize);
}
