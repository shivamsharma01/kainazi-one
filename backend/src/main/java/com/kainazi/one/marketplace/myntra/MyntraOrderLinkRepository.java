package com.kainazi.one.marketplace.myntra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MyntraOrderLinkRepository extends JpaRepository<MyntraOrderLink, UUID> {

    Optional<MyntraOrderLink> findByTenantIdAndChannelConnectionIdAndSellerOrderId(
            UUID tenantId, UUID channelConnectionId, String sellerOrderId);

    Optional<MyntraOrderLink> findByTenantIdAndChannelConnectionIdAndOrderId(
            UUID tenantId, UUID channelConnectionId, UUID orderId);

    List<MyntraOrderLink> findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(
            UUID tenantId, UUID channelConnectionId);
}
