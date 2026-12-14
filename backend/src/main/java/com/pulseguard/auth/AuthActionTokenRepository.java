package com.pulseguard.auth;

import com.pulseguard.auth.AuthActionTokenEntity.Purpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AuthActionTokenRepository extends JpaRepository<AuthActionTokenEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AuthActionTokenEntity> findByTokenHashAndPurpose(String tokenHash, Purpose purpose);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AuthActionTokenEntity t
               set t.usedAt = :usedAt
             where t.userId = :userId
               and t.purpose = :purpose
               and t.usedAt is null
            """)
    int invalidateUnusedForUserAndPurpose(
            @Param("userId") UUID userId,
            @Param("purpose") Purpose purpose,
            @Param("usedAt") Instant usedAt);
}
