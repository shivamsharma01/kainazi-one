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
@Table(name = "fulfillment_status_history")
public class FulfillmentStatusHistory {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "fulfillment_id", nullable = false, length = 36)
    private UUID fulfillmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 32)
    private FulfillmentStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private FulfillmentStatus newStatus;

    @Column(length = 500)
    private String reason;

    @Column(name = "performed_by_user_id", nullable = false, length = 36)
    private UUID performedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected FulfillmentStatusHistory() {
    }

    public FulfillmentStatusHistory(
            UUID id,
            UUID tenantId,
            UUID fulfillmentId,
            FulfillmentStatus previousStatus,
            FulfillmentStatus newStatus,
            String reason,
            UUID performedByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.fulfillmentId = fulfillmentId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
        this.performedByUserId = performedByUserId;
        this.createdAt = createdAt;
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

    public FulfillmentStatus getPreviousStatus() {
        return previousStatus;
    }

    public FulfillmentStatus getNewStatus() {
        return newStatus;
    }

    public String getReason() {
        return reason;
    }

    public UUID getPerformedByUserId() {
        return performedByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
