package com.kainazi.one.fulfillment;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FulfillmentStatusHistoryRepository extends JpaRepository<FulfillmentStatusHistory, UUID> {

    List<FulfillmentStatusHistory> findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(
            UUID fulfillmentId, UUID tenantId);
}
