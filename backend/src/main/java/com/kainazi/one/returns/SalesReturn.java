package com.kainazi.one.returns;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "returns")
public class SalesReturn {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "return_number", nullable = false, length = 40)
    private String returnNumber;

    @Column(name = "order_id", nullable = false, length = 36)
    private UUID orderId;

    @Column(name = "fulfillment_id", length = 36)
    private UUID fulfillmentId;

    @Column(name = "shipment_id", length = 36)
    private UUID shipmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_type", nullable = false, length = 32)
    private ReturnType returnType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReturnStatus status;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(length = 1000)
    private String notes;

    @Column(name = "created_by_user_id", nullable = false, length = 36)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected SalesReturn() {
    }

    public SalesReturn(
            UUID id,
            UUID tenantId,
            String returnNumber,
            UUID orderId,
            UUID fulfillmentId,
            UUID shipmentId,
            ReturnType returnType,
            ReturnStatus status,
            String reason,
            String notes,
            UUID createdByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.returnNumber = returnNumber;
        this.orderId = orderId;
        this.fulfillmentId = fulfillmentId;
        this.shipmentId = shipmentId;
        this.returnType = returnType;
        this.status = status;
        this.reason = reason;
        this.notes = notes;
        this.createdByUserId = createdByUserId;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getReturnNumber() {
        return returnNumber;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getFulfillmentId() {
        return fulfillmentId;
    }

    public UUID getShipmentId() {
        return shipmentId;
    }

    public ReturnType getReturnType() {
        return returnType;
    }

    public ReturnStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void transitionTo(ReturnStatus next, Instant at) {
        ReturnStatusTransitions.requireAllowed(status, next);
        this.status = next;
        this.updatedAt = at;
        if (next == ReturnStatus.RECEIVED) {
            this.receivedAt = at;
        }
        if (next == ReturnStatus.COMPLETED) {
            this.completedAt = at;
        }
    }
}
