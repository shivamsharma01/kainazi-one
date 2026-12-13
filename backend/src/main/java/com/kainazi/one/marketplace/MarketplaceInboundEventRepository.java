package com.kainazi.one.marketplace;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MarketplaceInboundEventRepository extends JpaRepository<MarketplaceInboundEvent, UUID> {

    Optional<MarketplaceInboundEvent> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from MarketplaceInboundEvent e where e.id = :id and e.tenantId = :tenantId")
    Optional<MarketplaceInboundEvent> findByIdAndTenantIdForUpdate(
            @Param("id") UUID id, @Param("tenantId") UUID tenantId);

    Optional<MarketplaceInboundEvent> findByTenantIdAndChannelConnectionIdAndExternalEventId(
            UUID tenantId, UUID channelConnectionId, String externalEventId);

    Page<MarketplaceInboundEvent> findByTenantIdOrderByReceivedAtDesc(UUID tenantId, Pageable pageable);

    Page<MarketplaceInboundEvent> findByTenantIdAndChannelConnectionIdOrderByReceivedAtDesc(
            UUID tenantId, UUID channelConnectionId, Pageable pageable);
}
