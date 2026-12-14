package com.kainazi.one.fulfillment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FulfillmentRepository extends JpaRepository<Fulfillment, UUID> {

    Optional<Fulfillment> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndFulfillmentNumber(UUID tenantId, String fulfillmentNumber);

    List<Fulfillment> findByTenantIdAndOrderIdAndStatusNot(UUID tenantId, UUID orderId, FulfillmentStatus status);

    List<Fulfillment> findByTenantIdAndOrderIdOrderByCreatedAtAsc(UUID tenantId, UUID orderId);

    @Query(
            """
            select f from Fulfillment f
            where f.tenantId = :tenantId and f.orderId in :orderIds
            order by f.orderId asc, f.createdAt asc
            """)
    List<Fulfillment> findByTenantIdAndOrderIdInOrderByOrderIdAscCreatedAtAsc(
            @Param("tenantId") UUID tenantId, @Param("orderIds") Collection<UUID> orderIds);

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<FulfillmentStatus> statuses);

    @Query(
            """
            SELECT f FROM Fulfillment f
            WHERE f.tenantId = :tenantId
              AND (:status IS NULL OR f.status = :status)
              AND (:orderId IS NULL OR f.orderId = :orderId)
              AND (:q IS NULL OR LOWER(f.fulfillmentNumber) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:warehouseId IS NULL OR EXISTS (
                    SELECT 1 FROM FulfillmentItem i
                    WHERE i.fulfillmentId = f.id AND i.tenantId = :tenantId AND i.warehouseId = :warehouseId))
            """)
    Page<Fulfillment> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("status") FulfillmentStatus status,
            @Param("orderId") UUID orderId,
            @Param("warehouseId") UUID warehouseId,
            Pageable pageable);

    @Query(
            """
            select case when count(f) > 0 then true else false end from Fulfillment f
            where f.tenantId = :tenantId
              and f.status not in (
                    com.kainazi.one.fulfillment.FulfillmentStatus.CANCELLED,
                    com.kainazi.one.fulfillment.FulfillmentStatus.DISPATCHED)
              and exists (
                    select 1 from FulfillmentItem i
                    where i.fulfillmentId = f.id
                      and i.tenantId = :tenantId
                      and i.warehouseId = :warehouseId)
            """)
    boolean existsOpenWorkForWarehouse(
            @Param("tenantId") UUID tenantId, @Param("warehouseId") UUID warehouseId);
}
