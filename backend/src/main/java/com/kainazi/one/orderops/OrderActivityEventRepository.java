package com.kainazi.one.orderops;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderActivityEventRepository extends JpaRepository<OrderActivityEvent, UUID> {
    List<OrderActivityEvent> findByTenantIdAndOrderIdOrderByCreatedAtAsc(UUID tenantId, UUID orderId);

    List<OrderActivityEvent> findByTenantIdAndEventTypeOrderByCreatedAtAsc(UUID tenantId, String eventType);

    long countByTenantIdAndEventType(UUID tenantId, String eventType);

    boolean existsByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);
}
