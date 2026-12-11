package com.kainazi.one.returns;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReturnItemRepository extends JpaRepository<ReturnItem, UUID> {

    Optional<ReturnItem> findByIdAndTenantId(UUID id, UUID tenantId);

    List<ReturnItem> findByReturnIdAndTenantIdOrderByCreatedAtAsc(UUID returnId, UUID tenantId);

    List<ReturnItem> findByTenantIdAndReturnIdIn(UUID tenantId, Collection<UUID> returnIds);

    @Query(
            """
            SELECT COALESCE(SUM(i.requestedQuantity), 0) FROM ReturnItem i
            JOIN SalesReturn r ON r.id = i.returnId
            WHERE i.tenantId = :tenantId
              AND i.orderItemId = :orderItemId
              AND r.status NOT IN :excluded
            """)
    int sumRequestedForOrderItem(
            @Param("tenantId") UUID tenantId,
            @Param("orderItemId") UUID orderItemId,
            @Param("excluded") Collection<ReturnStatus> excluded);

    default int sumActiveRequestedForOrderItem(UUID tenantId, UUID orderItemId) {
        return sumRequestedForOrderItem(
                tenantId, orderItemId, List.of(ReturnStatus.REJECTED, ReturnStatus.CANCELLED));
    }
}
