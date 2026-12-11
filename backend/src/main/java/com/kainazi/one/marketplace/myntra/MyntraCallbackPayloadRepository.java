package com.kainazi.one.marketplace.myntra;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MyntraCallbackPayloadRepository extends JpaRepository<MyntraCallbackPayload, UUID> {

    Optional<MyntraCallbackPayload> findByInboundEventIdAndTenantId(UUID inboundEventId, UUID tenantId);
}
