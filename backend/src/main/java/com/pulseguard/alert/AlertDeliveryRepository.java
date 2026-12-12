package com.pulseguard.alert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AlertDeliveryRepository extends JpaRepository<AlertDeliveryEntity, UUID> {

    List<AlertDeliveryEntity> findByIncidentIdOrderByAttemptedAtDesc(UUID incidentId);
}
