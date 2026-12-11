package com.kainazi.one.inventory;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, UUID> {

    Optional<InventoryReservation> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<InventoryReservation> findByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
            UUID tenantId, UUID skuId, UUID warehouseId, String referenceId, ReservationStatus status);

    boolean existsByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
            UUID tenantId, UUID skuId, UUID warehouseId, String referenceId, ReservationStatus status);
}
