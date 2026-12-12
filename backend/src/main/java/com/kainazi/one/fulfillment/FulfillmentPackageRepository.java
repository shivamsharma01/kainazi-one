package com.kainazi.one.fulfillment;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FulfillmentPackageRepository extends JpaRepository<FulfillmentPackage, UUID> {

    Optional<FulfillmentPackage> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            select p from FulfillmentPackage p
            where p.id = :id and p.tenantId = :tenantId
            """)
    Optional<FulfillmentPackage> findByIdAndTenantIdForUpdate(
            @Param("id") UUID id, @Param("tenantId") UUID tenantId);

    List<FulfillmentPackage> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    boolean existsByFulfillmentIdAndPackageReference(UUID fulfillmentId, String packageReference);
}
