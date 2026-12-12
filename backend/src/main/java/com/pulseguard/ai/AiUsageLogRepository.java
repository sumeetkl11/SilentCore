package com.pulseguard.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLogEntity, UUID> {

    List<AiUsageLogEntity> findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(UUID userId, Instant since);
}
