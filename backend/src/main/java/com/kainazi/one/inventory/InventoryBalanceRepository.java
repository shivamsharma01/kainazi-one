package com.kainazi.one.inventory;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * Inserts a zero balance if missing. Does not poison the surrounding transaction on conflict
     * (unlike catch-and-retry after {@code saveAndFlush} uniqueness failure).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
                    INSERT IGNORE INTO inventory_balances
                      (id, tenant_id, sku_id, warehouse_id, on_hand_quantity, reserved_quantity, version, created_at, updated_at)
                    VALUES
                      (:id, :tenantId, :skuId, :warehouseId, 0, 0, 0, :createdAt, :updatedAt)
                    """,
            nativeQuery = true)
    int insertIgnoreBalance(
            @Param("id") String id,
            @Param("tenantId") String tenantId,
            @Param("skuId") String skuId,
            @Param("warehouseId") String warehouseId,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt);

    Page<InventoryBalance> findByTenantId(UUID tenantId, Pageable pageable);

    Page<InventoryBalance> findByTenantIdAndSkuId(UUID tenantId, UUID skuId, Pageable pageable);

    Page<InventoryBalance> findByTenantIdAndWarehouseId(UUID tenantId, UUID warehouseId, Pageable pageable);

    Page<InventoryBalance> findByTenantIdAndSkuIdAndWarehouseId(
            UUID tenantId, UUID skuId, UUID warehouseId, Pageable pageable);

    @Query(
            """
            select case when count(b) > 0 then true else false end from InventoryBalance b
            where b.tenantId = :tenantId
              and b.warehouseId = :warehouseId
              and (b.onHandQuantity > 0 or b.reservedQuantity > 0)
            """)
    boolean existsStockOrReservation(
            @Param("tenantId") UUID tenantId, @Param("warehouseId") UUID warehouseId);
}
