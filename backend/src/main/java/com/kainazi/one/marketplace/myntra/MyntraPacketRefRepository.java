package com.kainazi.one.marketplace.myntra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MyntraPacketRefRepository extends JpaRepository<MyntraPacketRef, UUID> {

    Optional<MyntraPacketRef> findByTenantIdAndChannelConnectionIdAndPacketId(
            UUID tenantId, UUID channelConnectionId, String packetId);

    Optional<MyntraPacketRef> findFirstByTenantIdAndChannelConnectionIdAndTrackingNumber(
            UUID tenantId, UUID channelConnectionId, String trackingNumber);

    List<MyntraPacketRef> findByTenantIdAndChannelConnectionIdOrderByUpdatedAtDesc(
            UUID tenantId, UUID channelConnectionId);
}
