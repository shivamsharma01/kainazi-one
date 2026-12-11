package com.kainazi.one.inventory;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryBalanceRepository extends JpaRepository<InventoryBalance, UUID> {

    Optional<InventoryBalance> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<InventoryBalance> findByTenantIdAndSkuIdAndWarehouseId(UUID tenantId, UUID skuId, UUID warehouseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select b from InventoryBalance b
            where b.tenantId = :tenantId and b.skuId = :skuId and b.warehouseId = :warehouseId
            """)
    Optional<InventoryBalance> findForUpdate(
            @Param("tenantId") UUID tenantId, @Param("skuId") UUID skuId, @Param("warehouseId") UUID warehouseId);

    Page<InventoryBalance> findByTenantId(UUID tenantId, Pageable pageable);

    Page<InventoryBalance> findByTenantIdAndSkuId(UUID tenantId, UUID skuId, Pageable pageable);

    Page<InventoryBalance> findByTenantIdAndWarehouseId(UUID tenantId, UUID warehouseId, Pageable pageable);

    Page<InventoryBalance> findByTenantIdAndSkuIdAndWarehouseId(
            UUID tenantId, UUID skuId, UUID warehouseId, Pageable pageable);
}
