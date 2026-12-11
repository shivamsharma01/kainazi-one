package com.kainazi.one.fulfillment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pick_tasks")
public class PickTask {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "fulfillment_id", nullable = false, length = 36)
    private UUID fulfillmentId;

    @Column(name = "fulfillment_item_id", nullable = false, length = 36)
    private UUID fulfillmentItemId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "requested_quantity", nullable = false)
    private int requestedQuantity;

    @Column(name = "picked_quantity", nullable = false)
    private int pickedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PickTaskStatus status;

    @Column(name = "assigned_user_id", length = 36)
    private UUID assignedUserId;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PickTask() {
    }

    public PickTask(
            UUID id,
            UUID tenantId,
            UUID fulfillmentId,
            UUID fulfillmentItemId,
            UUID warehouseId,
            UUID skuId,
            int requestedQuantity,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.fulfillmentId = fulfillmentId;
        this.fulfillmentItemId = fulfillmentItemId;
        this.warehouseId = warehouseId;
        this.skuId = skuId;
        this.requestedQuantity = requestedQuantity;
        this.pickedQuantity = 0;
        this.status = PickTaskStatus.PENDING;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getFulfillmentId() {
        return fulfillmentId;
    }

    public UUID getFulfillmentItemId() {
        return fulfillmentItemId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getSkuId() {
        return skuId;
    }

    public int getRequestedQuantity() {
        return requestedQuantity;
    }

    public int getPickedQuantity() {
        return pickedQuantity;
    }

    public PickTaskStatus getStatus() {
        return status;
    }

    public UUID getAssignedUserId() {
        return assignedUserId;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void recordPick(int quantity, UUID userId, Instant updatedAt) {
        if (status == PickTaskStatus.COMPLETED || status == PickTaskStatus.SHORT) {
            throw new IllegalArgumentException("Pick task is already completed");
        }
        if (quantity < 0 || quantity > requestedQuantity) {
            throw new IllegalArgumentException("Picked quantity is invalid");
        }
        this.pickedQuantity = quantity;
        this.assignedUserId = userId;
        this.status = PickTaskStatus.IN_PROGRESS;
        this.updatedAt = updatedAt;
    }

    public void complete(Instant completedAt) {
        if (status == PickTaskStatus.COMPLETED || status == PickTaskStatus.SHORT) {
            throw new IllegalArgumentException("Pick task is already completed");
        }
        if (pickedQuantity < 0 || pickedQuantity > requestedQuantity) {
            throw new IllegalArgumentException("Picked quantity is invalid");
        }
        this.status = pickedQuantity < requestedQuantity ? PickTaskStatus.SHORT : PickTaskStatus.COMPLETED;
        this.completedAt = completedAt;
        this.updatedAt = completedAt;
    }
}
