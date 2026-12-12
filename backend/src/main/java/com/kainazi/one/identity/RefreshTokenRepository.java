package com.kainazi.one.identity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Atomically claims an active refresh token for rotation. At most one concurrent caller can
     * observe a non-zero update count for the same hash.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update RefreshToken t
            set t.revokedAt = :now
            where t.tokenHash = :tokenHash
              and t.revokedAt is null
              and t.expiresAt > :now
            """)
    int claimActiveForRotation(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update RefreshToken t
            set t.revokedAt = :now
            where t.familyId = :familyId
              and t.revokedAt is null
            """)
    int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

    long countByFamilyIdAndRevokedAtIsNull(UUID familyId);
}
