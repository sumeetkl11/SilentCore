package com.pulseguard.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncidentMemoryRepository extends JpaRepository<IncidentMemoryEntity, UUID> {

    interface SimilarMemoryProjection {
        UUID getIncidentId();
        String getSummary();
        String getResolutionNote();
        double getSimilarityScore();
        Instant getResolvedAt();
    }

    Optional<IncidentMemoryEntity> findByIncidentId(UUID incidentId);

    List<IncidentMemoryEntity> findByUserIdAndIncidentIdNot(UUID userId, UUID excludeIncidentId);

    @Query(value = """
            SELECT im.incident_id AS incidentId,
                   i.summary AS summary,
                   COALESCE(i.resolution_note, '') AS resolutionNote,
                   GREATEST(0.0, 1.0 - (im.embedding <=> CAST(:vec AS vector))) AS similarityScore,
                   i.resolved_at AS resolvedAt
            FROM incident_memories im
            JOIN incidents i ON i.id = im.incident_id
            WHERE im.user_id = :userId
              AND im.incident_id <> :excludeIncidentId
            ORDER BY im.embedding <=> CAST(:vec AS vector) ASC
            LIMIT 3
            """, nativeQuery = true)
    List<SimilarMemoryProjection> findTop3SimilarPgVector(
            @Param("userId") UUID userId,
            @Param("excludeIncidentId") UUID excludeIncidentId,
            @Param("vec") String vectorLiteral);
}
