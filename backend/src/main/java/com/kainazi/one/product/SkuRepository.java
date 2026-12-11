package com.kainazi.one.product;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkuRepository extends JpaRepository<Sku, UUID> {

    List<Sku> findByProductIdAndTenantIdOrderBySellerSkuCodeAsc(UUID productId, UUID tenantId);

    Optional<Sku> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndSellerSkuCode(UUID tenantId, String sellerSkuCode);

    boolean existsByTenantIdAndSellerSkuCodeAndIdNot(UUID tenantId, String sellerSkuCode, UUID id);

    Page<Sku> findByTenantIdAndSellerSkuCodeContainingIgnoreCase(UUID tenantId, String sellerSkuCode, Pageable pageable);
}
