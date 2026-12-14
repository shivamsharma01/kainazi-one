package com.kainazi.one.fulfillment;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PickTaskRepository extends JpaRepository<PickTask, UUID> {

    Optional<PickTask> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select t from PickTask t
            where t.id = :id and t.tenantId = :tenantId
            """)
    Optional<PickTask> findByIdAndTenantIdForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    List<PickTask> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    List<PickTask> findByTenantIdAndFulfillmentIdAndWarehouseId(
            UUID tenantId, UUID fulfillmentId, UUID warehouseId);

    /**
     * Includes in-progress picks (FulfillmentItem.pickedQuantity is only synced on completePick).
     */
    @Query(
            """
            SELECT COALESCE(SUM(t.pickedQuantity), 0) FROM PickTask t
            JOIN FulfillmentItem i ON i.id = t.fulfillmentItemId
            JOIN Fulfillment f ON f.id = i.fulfillmentId
            WHERE i.tenantId = :tenantId
              AND i.orderItemId = :orderItemId
              AND f.status <> :cancelled
            """)
    int sumPickedForOrderItem(
            @Param("tenantId") UUID tenantId,
            @Param("orderItemId") UUID orderItemId,
            @Param("cancelled") FulfillmentStatus cancelled);

    default int sumPickedForOrderItem(UUID tenantId, UUID orderItemId) {
        return sumPickedForOrderItem(tenantId, orderItemId, FulfillmentStatus.CANCELLED);
    }
}
