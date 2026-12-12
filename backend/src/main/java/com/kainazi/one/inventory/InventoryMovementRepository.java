package com.kainazi.one.inventory;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, UUID> {

    boolean existsByTenantIdAndMovementTypeAndReferenceId(
            UUID tenantId, InventoryMovementType movementType, String referenceId);

    Optional<InventoryMovement> findFirstByTenantIdAndMovementTypeAndReferenceIdOrderByCreatedAtAsc(
            UUID tenantId, InventoryMovementType movementType, String referenceId);

    @Query(
            """
            select m from InventoryMovement m
            where m.tenantId = :tenantId
              and (:skuId is null or m.skuId = :skuId)
              and (:warehouseId is null or m.warehouseId = :warehouseId)
              and (:movementType is null or m.movementType = :movementType)
              and (:referenceId is null or m.referenceId = :referenceId)
            """)
    Page<InventoryMovement> search(
            @Param("tenantId") UUID tenantId,
            @Param("skuId") UUID skuId,
            @Param("warehouseId") UUID warehouseId,
            @Param("movementType") InventoryMovementType movementType,
            @Param("referenceId") String referenceId,
            Pageable pageable);
}
