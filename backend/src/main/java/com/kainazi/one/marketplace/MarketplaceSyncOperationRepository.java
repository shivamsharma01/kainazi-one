package com.kainazi.one.marketplace;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketplaceSyncOperationRepository extends JpaRepository<MarketplaceSyncOperation, UUID> {

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<SyncStatus> statuses);

    Optional<MarketplaceSyncOperation> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<MarketplaceSyncOperation> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    Page<MarketplaceSyncOperation> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    Page<MarketplaceSyncOperation> findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(
            UUID tenantId, UUID channelConnectionId, Pageable pageable);

    List<MarketplaceSyncOperation> findByTenantIdAndChannelConnectionIdAndOperationTypeAndStatusIn(
            UUID tenantId,
            UUID channelConnectionId,
            SyncOperationType operationType,
            List<SyncStatus> statuses);
}
