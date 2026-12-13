package com.kainazi.one.shipping;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourierConfigurationRepository extends JpaRepository<CourierConfiguration, UUID> {

    Optional<CourierConfiguration> findByIdAndTenantId(UUID id, UUID tenantId);

    List<CourierConfiguration> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    boolean existsByTenantIdAndProviderCodeAndEnvironment(
            UUID tenantId, CourierProviderCode providerCode, CourierEnvironment environment);

    @Query(
            """
            SELECT c FROM CourierConfiguration c
            WHERE c.credentialsCiphertext IS NOT NULL AND c.credentialsCiphertext <> ''
            """)
    List<CourierConfiguration> findAllWithCredentials();
}
