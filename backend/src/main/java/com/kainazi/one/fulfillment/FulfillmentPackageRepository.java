package com.kainazi.one.fulfillment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FulfillmentPackageRepository extends JpaRepository<FulfillmentPackage, UUID> {

    Optional<FulfillmentPackage> findByIdAndTenantId(UUID id, UUID tenantId);

    List<FulfillmentPackage> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    boolean existsByFulfillmentIdAndPackageReference(UUID fulfillmentId, String packageReference);
}
