package com.kainazi.one.inventory;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, UUID> {

    Optional<InventoryReservation> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<InventoryReservation> findByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
            UUID tenantId, UUID skuId, UUID warehouseId, String referenceId, ReservationStatus status);

    boolean existsByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
            UUID tenantId, UUID skuId, UUID warehouseId, String referenceId, ReservationStatus status);

    List<InventoryReservation> findByTenantIdAndReferenceIdAndStatus(
            UUID tenantId, String referenceId, ReservationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select r from InventoryReservation r
            where r.id = :id and r.tenantId = :tenantId
            """)
    Optional<InventoryReservation> findByIdForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select r from InventoryReservation r
            where r.tenantId = :tenantId
              and r.skuId = :skuId
              and r.warehouseId = :warehouseId
              and r.referenceId = :referenceId
              and r.status = :status
            """)
    Optional<InventoryReservation> findActiveForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("skuId") UUID skuId,
            @Param("warehouseId") UUID warehouseId,
            @Param("referenceId") String referenceId,
            @Param("status") ReservationStatus status);
}
