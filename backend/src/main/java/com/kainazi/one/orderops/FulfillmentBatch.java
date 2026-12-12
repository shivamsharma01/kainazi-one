package com.kainazi.one.orderops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "fulfillment_batches")
public class FulfillmentBatch {
    @Id
    @Column(length = 36, nullable = false)
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;
    @Column(name = "batch_number", nullable = false, length = 40)
    private String batchNumber;
    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private BatchStatus status;
    @Column(name = "created_by_user_id", nullable = false, length = 36)
    private UUID createdByUserId;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "completed_at")
    private Instant completedAt;

    protected FulfillmentBatch() {}

    public FulfillmentBatch(UUID id, UUID tenantId, String batchNumber, UUID warehouseId, UUID createdByUserId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.batchNumber = batchNumber;
        this.warehouseId = warehouseId;
        this.status = BatchStatus.OPEN;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getBatchNumber() { return batchNumber; }
    public UUID getWarehouseId() { return warehouseId; }
    public BatchStatus getStatus() { return status; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }

    public void start(Instant now) {
        this.status = BatchStatus.PROCESSING;
        this.updatedAt = now;
    }

    public void complete(Instant now) {
        this.status = BatchStatus.COMPLETED;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void cancel(Instant now) {
        this.status = BatchStatus.CANCELLED;
        this.updatedAt = now;
    }
}
