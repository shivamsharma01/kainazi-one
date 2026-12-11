package com.kainazi.one.fulfillment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    Optional<Shipment> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Shipment> findByPackageIdAndTenantId(UUID packageId, UUID tenantId);

    boolean existsByPackageId(UUID packageId);

    boolean existsByTenantIdAndShipmentReference(UUID tenantId, String shipmentReference);

    List<Shipment> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    Page<Shipment> findByTenantId(UUID tenantId, Pageable pageable);
}
