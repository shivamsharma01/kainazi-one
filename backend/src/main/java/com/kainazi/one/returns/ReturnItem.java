package com.kainazi.one.returns;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "return_items")
public class ReturnItem {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "return_id", nullable = false, length = 36)
    private UUID returnId;

    @Column(name = "order_item_id", nullable = false, length = 36)
    private UUID orderItemId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "receiving_warehouse_id", length = 36)
    private UUID receivingWarehouseId;

    @Column(name = "requested_quantity", nullable = false)
    private int requestedQuantity;

    @Column(name = "received_quantity", nullable = false)
    private int receivedQuantity;

    @Column(name = "accepted_quantity", nullable = false)
    private int acceptedQuantity;

    @Column(name = "rejected_quantity", nullable = false)
    private int rejectedQuantity;

    @Column(name = "restocked_quantity", nullable = false)
    private int restockedQuantity;

    @Column(length = 500)
    private String reason;

    @Column(name = "inspection_notes", length = 1000)
    private String inspectionNotes;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private ReturnDisposition disposition;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ReturnItem() {
    }

    public ReturnItem(
            UUID id,
            UUID tenantId,
            UUID returnId,
            UUID orderItemId,
            UUID skuId,
            UUID warehouseId,
            int requestedQuantity,
            String reason,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.returnId = returnId;
        this.orderItemId = orderItemId;
        this.skuId = skuId;
        this.warehouseId = warehouseId;
        this.requestedQuantity = requestedQuantity;
        this.reason = reason;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getReturnId() {
        return returnId;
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

    public UUID getReceivingWarehouseId() {
        return receivingWarehouseId;
    }

    public int getRequestedQuantity() {
        return requestedQuantity;
    }

    public int getReceivedQuantity() {
        return receivedQuantity;
    }

    public int getAcceptedQuantity() {
        return acceptedQuantity;
    }

    public int getRejectedQuantity() {
        return rejectedQuantity;
    }

    public int getRestockedQuantity() {
        return restockedQuantity;
    }

    public String getReason() {
        return reason;
    }

    public String getInspectionNotes() {
        return inspectionNotes;
    }

    public ReturnDisposition getDisposition() {
        return disposition;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Warehouse that physically handles the goods: receiving warehouse when set, otherwise the original one. */
    public UUID effectiveWarehouseId() {
        return receivingWarehouseId != null ? receivingWarehouseId : warehouseId;
    }

    public void receive(int quantity, UUID receivingWarehouseId, Instant at) {
        if (quantity < 0 || quantity > requestedQuantity) {
            throw new IllegalArgumentException("Received quantity must be between 0 and the requested quantity");
        }
        this.receivedQuantity = quantity;
        this.receivingWarehouseId = receivingWarehouseId;
        this.updatedAt = at;
    }

    public void inspect(
            int accepted,
            int rejected,
            ReturnDisposition disposition,
            String inspectionNotes,
            UUID receivingWarehouseId,
            Instant at) {
        if (accepted < 0 || rejected < 0 || accepted + rejected > receivedQuantity) {
            throw new IllegalArgumentException("Accepted plus rejected quantity cannot exceed received quantity");
        }
        this.acceptedQuantity = accepted;
        this.rejectedQuantity = rejected;
        this.disposition = disposition;
        this.inspectionNotes = inspectionNotes;
        if (receivingWarehouseId != null) {
            this.receivingWarehouseId = receivingWarehouseId;
        }
        this.updatedAt = at;
    }

    public void markRestocked(int quantity, Instant at) {
        if (quantity < 1 || restockedQuantity > 0 || quantity > acceptedQuantity) {
            throw new IllegalArgumentException("Restock quantity is invalid");
        }
        this.restockedQuantity = quantity;
        this.updatedAt = at;
    }
}
