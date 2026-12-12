package com.pulseguard.scheduler;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SchedulerSettingRepository extends JpaRepository<SchedulerSettingEntity, UUID> {
}
