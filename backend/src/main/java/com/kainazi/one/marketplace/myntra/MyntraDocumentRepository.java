package com.kainazi.one.marketplace.myntra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MyntraDocumentRepository extends JpaRepository<MyntraDocument, UUID> {

    Optional<MyntraDocument> findByIdAndTenantId(UUID id, UUID tenantId);

    List<MyntraDocument> findByTenantIdAndChannelConnectionIdAndPacketIdOrderByCreatedAtDesc(
            UUID tenantId, UUID channelConnectionId, String packetId);
}
