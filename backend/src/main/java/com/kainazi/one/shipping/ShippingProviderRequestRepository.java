package com.kainazi.one.shipping;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShippingProviderRequestRepository extends JpaRepository<ShippingProviderRequest, UUID> {

    Optional<ShippingProviderRequest> findByTenantIdAndOperationAndIdempotencyKey(
            UUID tenantId, ShippingOperation operation, String idempotencyKey);
}
