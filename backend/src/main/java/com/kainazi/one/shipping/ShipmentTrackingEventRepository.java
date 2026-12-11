package com.kainazi.one.shipping;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentTrackingEventRepository extends JpaRepository<ShipmentTrackingEvent, UUID> {

    List<ShipmentTrackingEvent> findByShipmentIdAndTenantIdOrderByEventAtAsc(UUID shipmentId, UUID tenantId);

    Optional<ShipmentTrackingEvent> findByTenantIdAndShipmentIdAndProviderEventId(
            UUID tenantId, UUID shipmentId, String providerEventId);
}
