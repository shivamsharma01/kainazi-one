package com.kainazi.one.orderops;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderExceptionRepository extends JpaRepository<OrderExceptionEntity, UUID> {
    Optional<OrderExceptionEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("""
            SELECT e FROM OrderExceptionEntity e
            WHERE e.tenantId = :tenantId
              AND (:status IS NULL OR e.status = :status)
              AND (:type IS NULL OR e.exceptionType = :type)
              AND (:orderId IS NULL OR e.orderId = :orderId)
            """)
    Page<OrderExceptionEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") ExceptionStatus status,
            @Param("type") OrderExceptionType type,
            @Param("orderId") UUID orderId,
            Pageable pageable);

    @Query("""
            SELECT e.orderId FROM OrderExceptionEntity e
            WHERE e.tenantId = :tenantId AND e.status = com.kainazi.one.orderops.ExceptionStatus.OPEN
              AND e.orderId IN :orderIds
            """)
    List<UUID> findOpenOrderIds(@Param("tenantId") UUID tenantId, @Param("orderIds") Collection<UUID> orderIds);

    long countByTenantIdAndOrderIdAndStatus(UUID tenantId, UUID orderId, ExceptionStatus status);

    long countByTenantIdAndStatus(UUID tenantId, ExceptionStatus status);

    Optional<OrderExceptionEntity> findFirstByTenantIdAndSourceReferenceAndStatus(
            UUID tenantId, String sourceReference, ExceptionStatus status);
}
