package com.kainazi.one.fulfillment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FulfillmentItemRepository extends JpaRepository<FulfillmentItem, UUID> {

    Optional<FulfillmentItem> findByIdAndTenantId(UUID id, UUID tenantId);

    List<FulfillmentItem> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    @Query(
            """
            SELECT COALESCE(SUM(i.requestedQuantity), 0) FROM FulfillmentItem i
            JOIN Fulfillment f ON f.id = i.fulfillmentId
            WHERE i.tenantId = :tenantId
              AND i.orderItemId = :orderItemId
              AND f.status <> :cancelled
            """)
    int sumRequestedForOrderItem(
            @Param("tenantId") UUID tenantId,
            @Param("orderItemId") UUID orderItemId,
            @Param("cancelled") FulfillmentStatus cancelled);

    default int sumRequestedForOrderItem(UUID tenantId, UUID orderItemId) {
        return sumRequestedForOrderItem(tenantId, orderItemId, FulfillmentStatus.CANCELLED);
    }

    @Query(
            """
            SELECT COALESCE(SUM(i.dispatchedQuantity), 0) FROM FulfillmentItem i
            JOIN Fulfillment f ON f.id = i.fulfillmentId
            WHERE i.tenantId = :tenantId
              AND f.orderId = :orderId
              AND f.status <> :cancelled
            """)
    int sumDispatchedForOrder(
            @Param("tenantId") UUID tenantId,
            @Param("orderId") UUID orderId,
            @Param("cancelled") FulfillmentStatus cancelled);

    default int sumDispatchedForOrder(UUID tenantId, UUID orderId) {
        return sumDispatchedForOrder(tenantId, orderId, FulfillmentStatus.CANCELLED);
    }

    @Query(
            """
            SELECT COALESCE(SUM(i.dispatchedQuantity), 0) FROM FulfillmentItem i
            JOIN Fulfillment f ON f.id = i.fulfillmentId
            WHERE i.tenantId = :tenantId
              AND i.orderItemId = :orderItemId
              AND f.status <> :cancelled
            """)
    int sumDispatchedForOrderItem(
            @Param("tenantId") UUID tenantId,
            @Param("orderItemId") UUID orderItemId,
            @Param("cancelled") FulfillmentStatus cancelled);

    default int sumDispatchedForOrderItem(UUID tenantId, UUID orderItemId) {
        return sumDispatchedForOrderItem(tenantId, orderItemId, FulfillmentStatus.CANCELLED);
    }

    List<FulfillmentItem> findByTenantIdAndOrderItemId(UUID tenantId, UUID orderItemId);

    List<FulfillmentItem> findByTenantIdAndFulfillmentIdIn(UUID tenantId, Collection<UUID> fulfillmentIds);
}
