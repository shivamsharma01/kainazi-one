package com.kainazi.one.order;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {

    List<OrderItem> findByOrderIdAndTenantIdOrderByCreatedAtAsc(UUID orderId, UUID tenantId);

    @Query(
            """
            select i from OrderItem i
            where i.tenantId = :tenantId and i.orderId in :orderIds
            order by i.orderId asc, i.createdAt asc
            """)
    List<OrderItem> findByTenantIdAndOrderIdInOrderByOrderIdAscCreatedAtAsc(
            @Param("tenantId") UUID tenantId, @Param("orderIds") Collection<UUID> orderIds);
}
