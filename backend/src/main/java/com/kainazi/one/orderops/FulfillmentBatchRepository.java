package com.kainazi.one.orderops;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FulfillmentBatchRepository extends JpaRepository<FulfillmentBatch, UUID> {
    Optional<FulfillmentBatch> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM FulfillmentBatch b WHERE b.id = :id AND b.tenantId = :tenantId")
    Optional<FulfillmentBatch> findByIdAndTenantIdForUpdate(
            @Param("id") UUID id, @Param("tenantId") UUID tenantId);

    Page<FulfillmentBatch> findByTenantId(UUID tenantId, Pageable pageable);
    Page<FulfillmentBatch> findByTenantIdAndStatus(UUID tenantId, BatchStatus status, Pageable pageable);
    boolean existsByTenantIdAndBatchNumber(UUID tenantId, String batchNumber);
}
