package com.kainazi.one.fulfillment;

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
            SELECT f FROM Fulfillment f
            WHERE f.tenantId = :tenantId
              AND (:status IS NULL OR f.status = :status)
              AND (:orderId IS NULL OR f.orderId = :orderId)
              AND (:q IS NULL OR LOWER(f.fulfillmentNumber) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Fulfillment> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("status") FulfillmentStatus status,
            @Param("orderId") UUID orderId,
            Pageable pageable);
}
