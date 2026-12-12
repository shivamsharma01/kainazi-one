package com.kainazi.one.returns;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalesReturnRepository extends JpaRepository<SalesReturn, UUID> {

    Optional<SalesReturn> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM SalesReturn r WHERE r.id = :id AND r.tenantId = :tenantId")
    Optional<SalesReturn> findForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    boolean existsByTenantIdAndReturnNumber(UUID tenantId, String returnNumber);

    boolean existsByTenantIdAndShipmentIdAndReturnType(
            UUID tenantId, UUID shipmentId, ReturnType returnType);

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<ReturnStatus> statuses);

    @Query(
            """
            SELECT r FROM SalesReturn r
            WHERE r.tenantId = :tenantId
              AND (:status IS NULL OR r.status = :status)
              AND (:returnType IS NULL OR r.returnType = :returnType)
              AND (:fromDate IS NULL OR r.createdAt >= :fromDate)
              AND (:toDate IS NULL OR r.createdAt <= :toDate)
              AND (
                    :q IS NULL
                    OR LOWER(r.returnNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                    OR EXISTS (
                        SELECT 1 FROM com.kainazi.one.order.SalesOrder o
                        WHERE o.id = r.orderId
                          AND LOWER(o.internalOrderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                    )
                  )
              AND (
                    :warehouseId IS NULL
                    OR EXISTS (
                        SELECT 1 FROM ReturnItem i
                        WHERE i.returnId = r.id
                          AND i.tenantId = :tenantId
                          AND (i.warehouseId = :warehouseId OR i.receivingWarehouseId = :warehouseId)
                    )
                  )
            """)
    Page<SalesReturn> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("returnType") ReturnType returnType,
            @Param("status") ReturnStatus status,
            @Param("warehouseId") UUID warehouseId,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate,
            Pageable pageable);
}
