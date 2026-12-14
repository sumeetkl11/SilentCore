package com.pulseguard.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceDeployKeyRepository extends JpaRepository<WorkspaceDeployKeyEntity, UUID> {
    List<WorkspaceDeployKeyEntity> findByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);
    Optional<WorkspaceDeployKeyEntity> findByTokenHash(String tokenHash);
    Optional<WorkspaceDeployKeyEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
