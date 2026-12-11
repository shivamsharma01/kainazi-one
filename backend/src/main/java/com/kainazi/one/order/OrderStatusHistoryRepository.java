package com.kainazi.one.order;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, UUID> {

    List<OrderStatusHistory> findByOrderIdAndTenantIdOrderByCreatedAtAsc(UUID orderId, UUID tenantId);
}
