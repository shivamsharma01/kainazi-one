package com.kainazi.one.shipping;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentLabelRepository extends JpaRepository<ShipmentLabel, UUID> {

    Optional<ShipmentLabel> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<ShipmentLabel> findFirstByTenantIdAndShipmentIdAndBookingVersionOrderByCreatedAtDesc(
            UUID tenantId, UUID shipmentId, int bookingVersion);

    List<ShipmentLabel> findByShipmentIdAndTenantIdOrderByCreatedAtDesc(UUID shipmentId, UUID tenantId);
}
