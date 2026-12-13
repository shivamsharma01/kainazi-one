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

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    Optional<Shipment> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Shipment> findByPackageIdAndTenantId(UUID packageId, UUID tenantId);

    boolean existsByPackageIdAndTenantId(UUID packageId, UUID tenantId);

    boolean existsByTenantIdAndShipmentReference(UUID tenantId, String shipmentReference);

    List<Shipment> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    Page<Shipment> findByTenantId(UUID tenantId, Pageable pageable);

    long countByTenantIdAndBookingStatusIn(UUID tenantId, Collection<String> bookingStatuses);

    @Query(
            """
            SELECT s FROM Shipment s
            WHERE s.tenantId = :tenantId
              AND (:bookingStatus IS NULL OR s.bookingStatus = :bookingStatus)
              AND (:q IS NULL
                   OR LOWER(s.shipmentReference) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(s.trackingNumber, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(s.carrierName, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Shipment> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("bookingStatus") String bookingStatus,
            Pageable pageable);
}
