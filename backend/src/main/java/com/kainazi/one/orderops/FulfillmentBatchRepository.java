package com.kainazi.one.orderops;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FulfillmentBatchRepository extends JpaRepository<FulfillmentBatch, UUID> {
    Optional<FulfillmentBatch> findByIdAndTenantId(UUID id, UUID tenantId);
    Page<FulfillmentBatch> findByTenantId(UUID tenantId, Pageable pageable);
    Page<FulfillmentBatch> findByTenantIdAndStatus(UUID tenantId, BatchStatus status, Pageable pageable);
    boolean existsByTenantIdAndBatchNumber(UUID tenantId, String batchNumber);
}
