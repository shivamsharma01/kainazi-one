package com.kainazi.one.orderops;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FulfillmentBatchOrderRepository extends JpaRepository<FulfillmentBatchOrder, UUID> {
    List<FulfillmentBatchOrder> findByTenantIdAndBatchIdOrderByAddedAtAsc(UUID tenantId, UUID batchId);
    Optional<FulfillmentBatchOrder> findByTenantIdAndBatchIdAndOrderId(UUID tenantId, UUID batchId, UUID orderId);
    long countByTenantIdAndBatchId(UUID tenantId, UUID batchId);
    void deleteByTenantIdAndBatchIdAndOrderId(UUID tenantId, UUID batchId, UUID orderId);

    @Query("""
            SELECT m FROM FulfillmentBatchOrder m
            JOIN FulfillmentBatch b ON b.id = m.batchId
            WHERE m.tenantId = :tenantId AND m.orderId = :orderId
              AND b.status IN (com.kainazi.one.orderops.BatchStatus.OPEN, com.kainazi.one.orderops.BatchStatus.PROCESSING)
            """)
    List<FulfillmentBatchOrder> findActiveMemberships(@Param("tenantId") UUID tenantId, @Param("orderId") UUID orderId);

    @Query("""
            SELECT m FROM FulfillmentBatchOrder m
            JOIN FulfillmentBatch b ON b.id = m.batchId
            WHERE m.tenantId = :tenantId AND m.orderId IN :orderIds
              AND b.status IN (com.kainazi.one.orderops.BatchStatus.OPEN, com.kainazi.one.orderops.BatchStatus.PROCESSING)
            """)
    List<FulfillmentBatchOrder> findActiveMembershipsForOrders(
            @Param("tenantId") UUID tenantId, @Param("orderIds") Collection<UUID> orderIds);
}
