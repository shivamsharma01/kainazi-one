package com.kainazi.one.fulfillment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PickTaskRepository extends JpaRepository<PickTask, UUID> {

    Optional<PickTask> findByIdAndTenantId(UUID id, UUID tenantId);

    List<PickTask> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(UUID fulfillmentId, UUID tenantId);

    List<PickTask> findByTenantIdAndFulfillmentIdAndWarehouseId(
            UUID tenantId, UUID fulfillmentId, UUID warehouseId);
}
