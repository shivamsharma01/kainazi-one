package com.kainazi.one.marketplace;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketplaceInboundEventRepository extends JpaRepository<MarketplaceInboundEvent, UUID> {

    Optional<MarketplaceInboundEvent> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<MarketplaceInboundEvent> findByTenantIdAndChannelConnectionIdAndExternalEventId(
            UUID tenantId, UUID channelConnectionId, String externalEventId);

    Page<MarketplaceInboundEvent> findByTenantIdOrderByReceivedAtDesc(UUID tenantId, Pageable pageable);

    Page<MarketplaceInboundEvent> findByTenantIdAndChannelConnectionIdOrderByReceivedAtDesc(
            UUID tenantId, UUID channelConnectionId, Pageable pageable);
}
