package com.pulseguard.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WorkspaceRepository extends JpaRepository<WorkspaceEntity, UUID> {
    Optional<WorkspaceEntity> findFirstByOwnerUserIdAndPersonalTrue(UUID ownerUserId);
    Optional<WorkspaceEntity> findFirstByPublicSlugIgnoreCaseAndStatusPageEnabledTrue(String publicSlug);
    boolean existsByPublicSlugIgnoreCaseAndIdNot(String publicSlug, UUID id);
}
