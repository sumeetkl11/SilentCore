package com.pulseguard.workspace;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkspaceActivityLogRepository extends JpaRepository<WorkspaceActivityLogEntity, UUID> {
    List<WorkspaceActivityLogEntity> findByWorkspaceIdOrderByOccurredAtDesc(UUID workspaceId, Pageable pageable);
}
