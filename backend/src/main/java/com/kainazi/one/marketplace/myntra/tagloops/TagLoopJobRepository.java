package com.kainazi.one.marketplace.myntra.tagloops;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TagLoopJobRepository extends JpaRepository<TagLoopJob, UUID> {

    Optional<TagLoopJob> findByIdAndTenantIdAndChannelConnectionId(UUID id, UUID tenantId, UUID channelConnectionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select j from TagLoopJob j
            where j.id = :id and j.tenantId = :tenantId and j.channelConnectionId = :channelConnectionId
            """)
    Optional<TagLoopJob> findByIdAndTenantIdAndChannelConnectionIdForUpdate(
            @Param("id") UUID id,
            @Param("tenantId") UUID tenantId,
            @Param("channelConnectionId") UUID channelConnectionId);

    List<TagLoopJob> findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(
            UUID tenantId, UUID channelConnectionId);

    List<TagLoopJob> findByTenantIdAndChannelConnectionIdAndSourceChecksum(
            UUID tenantId, UUID channelConnectionId, String sourceChecksum);
}
