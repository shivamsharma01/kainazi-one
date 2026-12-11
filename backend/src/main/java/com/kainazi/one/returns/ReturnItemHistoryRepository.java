package com.kainazi.one.returns;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnItemHistoryRepository extends JpaRepository<ReturnItemHistory, UUID> {

    List<ReturnItemHistory> findByReturnIdAndTenantIdOrderByCreatedAtAsc(UUID returnId, UUID tenantId);
}
