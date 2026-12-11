package com.kainazi.one.returns;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnStatusHistoryRepository extends JpaRepository<ReturnStatusHistory, UUID> {

    List<ReturnStatusHistory> findByReturnIdAndTenantIdOrderByCreatedAtAsc(UUID returnId, UUID tenantId);
}
