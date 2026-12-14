package com.pulseguard.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MonitorGroupRepository extends JpaRepository<MonitorGroupEntity, UUID> {
    List<MonitorGroupEntity> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);
}
