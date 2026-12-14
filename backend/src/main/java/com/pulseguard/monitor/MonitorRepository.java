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

    long countByWorkspaceId(UUID workspaceId);

    long countByWorkspaceIdAndPausedFalse(UUID workspaceId);

    List<MonitorEntity> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    List<MonitorEntity> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

    Optional<MonitorEntity> findByIdAndUserId(UUID id, UUID userId);

    Optional<MonitorEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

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
