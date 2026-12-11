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
@Table(name = "fulfillments")
public class Fulfillment {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "order_id", nullable = false, length = 36)
    private UUID orderId;

    @Column(name = "fulfillment_number", nullable = false, length = 40)
    private String fulfillmentNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FulfillmentStatus status;

    @Column(name = "created_by_user_id", nullable = false, length = 36)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Fulfillment() {
    }

    public Fulfillment(
            UUID id,
            UUID tenantId,
            UUID orderId,
            String fulfillmentNumber,
            FulfillmentStatus status,
            UUID createdByUserId,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderId = orderId;
        this.fulfillmentNumber = fulfillmentNumber;
        this.status = status;
        this.createdByUserId = createdByUserId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getFulfillmentNumber() {
        return fulfillmentNumber;
    }

    public FulfillmentStatus getStatus() {
        return status;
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

    public void transitionTo(FulfillmentStatus next, Instant updatedAt) {
        FulfillmentStatusTransitions.requireAllowed(this.status, next);
        this.status = next;
        this.updatedAt = updatedAt;
    }
}
