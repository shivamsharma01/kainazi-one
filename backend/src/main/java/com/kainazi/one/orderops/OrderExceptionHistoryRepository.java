package com.kainazi.one.orderops;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderExceptionHistoryRepository extends JpaRepository<OrderExceptionHistory, UUID> {
    List<OrderExceptionHistory> findByTenantIdAndExceptionIdOrderByCreatedAtAsc(UUID tenantId, UUID exceptionId);
}
