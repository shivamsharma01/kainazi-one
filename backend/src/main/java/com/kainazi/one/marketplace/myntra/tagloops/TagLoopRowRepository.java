package com.kainazi.one.marketplace.myntra.tagloops;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TagLoopRowRepository extends JpaRepository<TagLoopRow, UUID> {

    List<TagLoopRow> findByTenantIdAndJobIdOrderBySourceRowNumberAsc(UUID tenantId, UUID jobId);

    Optional<TagLoopRow> findByIdAndTenantIdAndJobId(UUID id, UUID tenantId, UUID jobId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TagLoopRow r where r.tenantId = :tenantId and r.jobId = :jobId")
    int deleteAllForJob(@Param("tenantId") UUID tenantId, @Param("jobId") UUID jobId);
}
