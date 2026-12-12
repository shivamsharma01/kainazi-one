package com.kainazi.one.marketplace.myntra.tagloops;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagLoopAuditEventRepository extends JpaRepository<TagLoopAuditEvent, UUID> {

    List<TagLoopAuditEvent> findByTenantIdAndJobIdOrderByCreatedAtAsc(UUID tenantId, UUID jobId);
}
