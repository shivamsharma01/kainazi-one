package com.kainazi.one.marketplace;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarketplaceSyncAttemptRepository extends JpaRepository<MarketplaceSyncAttempt, UUID> {

    List<MarketplaceSyncAttempt> findBySyncOperationIdAndTenantIdOrderByAttemptNumberAsc(
            UUID syncOperationId, UUID tenantId);
}
