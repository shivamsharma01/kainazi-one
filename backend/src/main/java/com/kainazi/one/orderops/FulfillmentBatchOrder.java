package com.kainazi.one.orderops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "fulfillment_batch_orders")
public class FulfillmentBatchOrder {
    @Id
    @Column(length = 36, nullable = false)
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;
    @Column(name = "batch_id", nullable = false, length = 36)
    private UUID batchId;
    @Column(name = "order_id", nullable = false, length = 36)
    private UUID orderId;
    @Column(name = "added_at", nullable = false)
    private Instant addedAt;

    protected FulfillmentBatchOrder() {}

    public FulfillmentBatchOrder(UUID id, UUID tenantId, UUID batchId, UUID orderId, Instant addedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.batchId = batchId;
        this.orderId = orderId;
        this.addedAt = addedAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getBatchId() { return batchId; }
    public UUID getOrderId() { return orderId; }
    public Instant getAddedAt() { return addedAt; }
}
