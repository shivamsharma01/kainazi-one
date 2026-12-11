package com.kainazi.one.order;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, UUID> {

    Optional<SalesOrder> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<SalesOrder> findByTenantIdAndChannelConnectionIdAndExternalOrderId(
            UUID tenantId, UUID channelConnectionId, String externalOrderId);

    boolean existsByTenantIdAndInternalOrderNumber(UUID tenantId, String internalOrderNumber);

    @Query(
            """
            SELECT o FROM SalesOrder o
            WHERE o.tenantId = :tenantId
              AND (:q IS NULL OR LOWER(o.internalOrderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(o.externalOrderId, '')) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:status IS NULL OR o.status = :status)
              AND (:channelConnectionId IS NULL OR o.channelConnectionId = :channelConnectionId)
              AND (:source IS NULL OR o.orderSource = :source)
              AND (:fromDate IS NULL OR o.orderDate >= :fromDate)
              AND (:toDate IS NULL OR o.orderDate <= :toDate)
            """)
    Page<SalesOrder> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("status") OrderStatus status,
            @Param("channelConnectionId") UUID channelConnectionId,
            @Param("source") OrderSource source,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate,
            Pageable pageable);
}
