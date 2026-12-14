package com.pulseguard.scheduler;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SchedulerSettingRepository extends JpaRepository<SchedulerSettingEntity, UUID> {
    Optional<SchedulerSettingEntity> findFirstByWorkspaceId(UUID workspaceId);
}
