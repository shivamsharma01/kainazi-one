package com.kainazi.one.marketplace.myntra.tagloops;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagLoopJobRepository extends JpaRepository<TagLoopJob, UUID> {

    Optional<TagLoopJob> findByIdAndTenantIdAndChannelConnectionId(UUID id, UUID tenantId, UUID channelConnectionId);

    List<TagLoopJob> findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(
            UUID tenantId, UUID channelConnectionId);

    List<TagLoopJob> findByTenantIdAndChannelConnectionIdAndSourceChecksum(
            UUID tenantId, UUID channelConnectionId, String sourceChecksum);
}
