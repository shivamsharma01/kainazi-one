package com.kainazi.one.fulfillment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "fulfillment_items")
public class FulfillmentItem {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "fulfillment_id", nullable = false, length = 36)
    private UUID fulfillmentId;

    @Column(name = "order_item_id", nullable = false, length = 36)
    private UUID orderItemId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "requested_quantity", nullable = false)
    private int requestedQuantity;

    @Column(name = "picked_quantity", nullable = false)
    private int pickedQuantity;

    @Column(name = "packed_quantity", nullable = false)
    private int packedQuantity;

    @Column(name = "dispatched_quantity", nullable = false)
    private int dispatchedQuantity;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FulfillmentItem() {
    }

    public FulfillmentItem(
            UUID id,
            UUID tenantId,
            UUID fulfillmentId,
            UUID orderItemId,
            UUID skuId,
            UUID warehouseId,
            int requestedQuantity,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.fulfillmentId = fulfillmentId;
        this.orderItemId = orderItemId;
        this.skuId = skuId;
        this.warehouseId = warehouseId;
        this.requestedQuantity = requestedQuantity;
        this.pickedQuantity = 0;
        this.packedQuantity = 0;
        this.dispatchedQuantity = 0;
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

    public UUID getOrderItemId() {
        return orderItemId;
    }

    public UUID getSkuId() {
        return skuId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public int getRequestedQuantity() {
        return requestedQuantity;
    }

    public int getPickedQuantity() {
        return pickedQuantity;
    }

    public int getPackedQuantity() {
        return packedQuantity;
    }

    public int getDispatchedQuantity() {
        return dispatchedQuantity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setPickedQuantity(int pickedQuantity, Instant updatedAt) {
        if (pickedQuantity < 0 || pickedQuantity > requestedQuantity) {
            throw new IllegalArgumentException("Picked quantity is invalid");
        }
        this.pickedQuantity = pickedQuantity;
        this.updatedAt = updatedAt;
    }

    /**
     * After a short pick, clamp requested down to picked so outstanding quantity is freed for a later
     * fulfillment wave. Idempotent when already clamped.
     */
    public int clampRequestedToPicked(Instant updatedAt) {
        if (pickedQuantity > requestedQuantity) {
            throw new IllegalArgumentException("Picked quantity exceeds requested quantity");
        }
        int released = requestedQuantity - pickedQuantity;
        if (released > 0) {
            this.requestedQuantity = pickedQuantity;
            this.updatedAt = updatedAt;
        }
        return released;
    }

    /** Quantity still held against the order reservation for this line (undispicked requested). */
    public int undispickedRequested() {
        return Math.max(0, requestedQuantity - dispatchedQuantity);
    }

    public void addPackedQuantity(int delta, Instant updatedAt) {
        int next = packedQuantity + delta;
        if (delta < 1 || next > pickedQuantity) {
            throw new IllegalArgumentException("Packed quantity exceeds picked quantity");
        }
        this.packedQuantity = next;
        this.updatedAt = updatedAt;
    }

    public void addDispatchedQuantity(int delta, Instant updatedAt) {
        int next = dispatchedQuantity + delta;
        if (delta < 1 || next > packedQuantity) {
            throw new IllegalArgumentException("Dispatched quantity exceeds packed quantity");
        }
        this.dispatchedQuantity = next;
        this.updatedAt = updatedAt;
    }

    public int remainingPackable() {
        return pickedQuantity - packedQuantity;
    }
}
