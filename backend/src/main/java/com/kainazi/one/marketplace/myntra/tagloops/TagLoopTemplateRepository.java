package com.kainazi.one.marketplace.myntra.tagloops;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagLoopTemplateRepository extends JpaRepository<TagLoopTemplate, UUID> {

    Optional<TagLoopTemplate> findByIdAndTenantIdAndChannelConnectionId(
            UUID id, UUID tenantId, UUID channelConnectionId);

    Optional<TagLoopTemplate> findByTenantIdAndChannelConnectionIdAndContentChecksum(
            UUID tenantId, UUID channelConnectionId, String contentChecksum);

    List<TagLoopTemplate> findByTenantIdAndChannelConnectionIdAndActiveTrueOrderByCreatedAtDesc(
            UUID tenantId, UUID channelConnectionId);
}
