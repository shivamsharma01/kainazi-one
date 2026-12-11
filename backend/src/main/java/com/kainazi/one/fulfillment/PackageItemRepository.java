package com.kainazi.one.fulfillment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PackageItemRepository extends JpaRepository<PackageItem, UUID> {

    List<PackageItem> findByPackageIdAndTenantId(UUID packageId, UUID tenantId);

    List<PackageItem> findByTenantIdAndPackageIdIn(UUID tenantId, Collection<UUID> packageIds);

    Optional<PackageItem> findByPackageIdAndFulfillmentItemId(UUID packageId, UUID fulfillmentItemId);

    @Query(
            """
            SELECT COALESCE(SUM(p.quantity), 0) FROM PackageItem p
            WHERE p.tenantId = :tenantId AND p.fulfillmentItemId = :fulfillmentItemId
            """)
    int sumQuantityForFulfillmentItem(
            @Param("tenantId") UUID tenantId, @Param("fulfillmentItemId") UUID fulfillmentItemId);
}
