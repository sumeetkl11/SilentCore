package com.pulseguard.checker;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface CheckResultRepository extends JpaRepository<CheckResultEntity, Long> {

    List<CheckResultEntity> findByMonitorIdOrderByCheckedAtDesc(UUID monitorId, Pageable pageable);

    List<CheckResultEntity> findByCheckedAtGreaterThanEqualAndCheckedAtLessThan(
            Instant startInclusive,
            Instant endExclusive);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from CheckResultEntity c where c.checkedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
