package com.kainazi.one.marketplace.myntra.tagloops;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagLoopRowRepository extends JpaRepository<TagLoopRow, UUID> {

    List<TagLoopRow> findByTenantIdAndJobIdOrderBySourceRowNumberAsc(UUID tenantId, UUID jobId);

    Optional<TagLoopRow> findByIdAndTenantIdAndJobId(UUID id, UUID tenantId, UUID jobId);

    void deleteByTenantIdAndJobId(UUID tenantId, UUID jobId);
}
