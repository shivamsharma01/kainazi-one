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
@Table(name = "return_item_history")
public class ReturnItemHistory {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "return_id", nullable = false, length = 36)
    private UUID returnId;

    @Column(name = "return_item_id", nullable = false, length = 36)
    private UUID returnItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 32)
    private ReturnItemEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private ReturnDisposition disposition;

    @Column(name = "received_quantity")
    private Integer receivedQuantity;

    @Column(name = "accepted_quantity")
    private Integer acceptedQuantity;

    @Column(name = "rejected_quantity")
    private Integer rejectedQuantity;

    @Column(name = "restocked_quantity")
    private Integer restockedQuantity;

    @Column(length = 1000)
    private String notes;

    @Column(name = "performed_by_user_id", nullable = false, length = 36)
    private UUID performedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReturnItemHistory() {
    }

    public ReturnItemHistory(
            UUID id,
            UUID tenantId,
            UUID returnId,
            UUID returnItemId,
            ReturnItemEventType eventType,
            ReturnDisposition disposition,
            Integer receivedQuantity,
            Integer acceptedQuantity,
            Integer rejectedQuantity,
            Integer restockedQuantity,
            String notes,
            UUID performedByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.returnId = returnId;
        this.returnItemId = returnItemId;
        this.eventType = eventType;
        this.disposition = disposition;
        this.receivedQuantity = receivedQuantity;
        this.acceptedQuantity = acceptedQuantity;
        this.rejectedQuantity = rejectedQuantity;
        this.restockedQuantity = restockedQuantity;
        this.notes = notes;
        this.performedByUserId = performedByUserId;
        this.createdAt = createdAt;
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

    public UUID getReturnItemId() {
        return returnItemId;
    }

    public ReturnItemEventType getEventType() {
        return eventType;
    }

    public ReturnDisposition getDisposition() {
        return disposition;
    }

    public Integer getReceivedQuantity() {
        return receivedQuantity;
    }

    public Integer getAcceptedQuantity() {
        return acceptedQuantity;
    }

    public Integer getRejectedQuantity() {
        return rejectedQuantity;
    }

    public Integer getRestockedQuantity() {
        return restockedQuantity;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getPerformedByUserId() {
        return performedByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
