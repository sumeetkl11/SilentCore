package com.pulseguard.drift;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SchemaBaselineRepository extends JpaRepository<SchemaBaselineEntity, UUID> {

    Optional<SchemaBaselineEntity> findByMonitorIdAndActiveTrue(UUID monitorId);

    Optional<SchemaBaselineEntity> findTopByMonitorIdOrderByVersionDesc(UUID monitorId);

    List<SchemaBaselineEntity> findByMonitorIdOrderByVersionDesc(UUID monitorId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update SchemaBaselineEntity b set b.active = false, b.updatedAt = :updatedAt where b.monitorId = :monitorId and b.active = true")
    int deactivateActiveForMonitor(@Param("monitorId") UUID monitorId, @Param("updatedAt") Instant updatedAt);
}
