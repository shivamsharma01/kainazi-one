package com.kainazi.one.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, UUID> {

    Optional<SalesOrder> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select o from SalesOrder o
            where o.id = :id and o.tenantId = :tenantId
            """)
    Optional<SalesOrder> findByIdAndTenantIdForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    List<SalesOrder> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    Optional<SalesOrder> findByTenantIdAndChannelConnectionIdAndExternalOrderId(
            UUID tenantId, UUID channelConnectionId, String externalOrderId);

    boolean existsByTenantIdAndInternalOrderNumber(UUID tenantId, String internalOrderNumber);

    long countByTenantIdAndStatus(UUID tenantId, OrderStatus status);

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<OrderStatus> statuses);

    @Query(
            """
            SELECT DISTINCT o FROM SalesOrder o
            WHERE o.tenantId = :tenantId
              AND (:q IS NULL OR LOWER(o.internalOrderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(o.externalOrderId, '')) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:internalOrderId IS NULL OR LOWER(o.internalOrderNumber) LIKE LOWER(CONCAT('%', :internalOrderId, '%')))
              AND (:externalOrderId IS NULL OR LOWER(COALESCE(o.externalOrderId, '')) LIKE LOWER(CONCAT('%', :externalOrderId, '%')))
              AND (:status IS NULL OR o.status = :status)
              AND (:channelConnectionId IS NULL OR o.channelConnectionId = :channelConnectionId)
              AND (:channelIdsEmpty = TRUE OR o.channelConnectionId IN :channelIds)
              AND (:source IS NULL OR o.orderSource = :source)
              AND (:fromDate IS NULL OR o.orderDate >= :fromDate)
              AND (:toDate IS NULL OR o.orderDate <= :toDate)
              AND (:slaBefore IS NULL OR (o.slaDeadline IS NOT NULL AND o.slaDeadline <= :slaBefore))
              AND (:slaAfter IS NULL OR (o.slaDeadline IS NOT NULL AND o.slaDeadline >= :slaAfter))
              AND (:warehouseId IS NULL OR EXISTS (
                    SELECT 1 FROM OrderItem i
                    WHERE i.orderId = o.id AND i.tenantId = :tenantId AND i.warehouseId = :warehouseId))
              AND (:sku IS NULL OR EXISTS (
                    SELECT 1 FROM OrderItem i
                    WHERE i.orderId = o.id AND i.tenantId = :tenantId
                      AND LOWER(i.sellerSkuCode) LIKE LOWER(CONCAT('%', :sku, '%'))))
            """)
    Page<SalesOrder> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("internalOrderId") String internalOrderId,
            @Param("externalOrderId") String externalOrderId,
            @Param("status") OrderStatus status,
            @Param("channelConnectionId") UUID channelConnectionId,
            @Param("channelIds") Collection<UUID> channelIds,
            @Param("channelIdsEmpty") boolean channelIdsEmpty,
            @Param("source") OrderSource source,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate,
            @Param("slaBefore") Instant slaBefore,
            @Param("slaAfter") Instant slaAfter,
            @Param("warehouseId") UUID warehouseId,
            @Param("sku") String sku,
            Pageable pageable);
}
