package com.pulseguard.incident;

import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<IncidentEntity, UUID> {

    Optional<IncidentEntity> findByIdAndUserId(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<IncidentEntity> findFirstByMonitorIdAndKindAndStatusInOrderByOpenedAtDesc(
            UUID monitorId,
            IncidentKind kind,
            Collection<IncidentStatus> statuses);

    List<IncidentEntity> findByMonitorIdAndKindAndStatusIn(
            UUID monitorId,
            IncidentKind kind,
            Collection<IncidentStatus> statuses);

    List<IncidentEntity> findByUserIdOrderByOpenedAtDesc(UUID userId);

    List<IncidentEntity> findByUserIdAndStatusOrderByOpenedAtDesc(UUID userId, IncidentStatus status);

    List<IncidentEntity> findByUserIdAndKindOrderByOpenedAtDesc(UUID userId, IncidentKind kind);

    List<IncidentEntity> findByUserIdAndStatusAndKindOrderByOpenedAtDesc(
            UUID userId,
            IncidentStatus status,
            IncidentKind kind);
}
