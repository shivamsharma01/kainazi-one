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
@Table(name = "return_status_history")
public class ReturnStatusHistory {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "return_id", nullable = false, length = 36)
    private UUID returnId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 32)
    private ReturnStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private ReturnStatus newStatus;

    @Column(length = 500)
    private String reason;

    @Column(name = "performed_by_user_id", nullable = false, length = 36)
    private UUID performedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReturnStatusHistory() {
    }

    public ReturnStatusHistory(
            UUID id,
            UUID tenantId,
            UUID returnId,
            ReturnStatus previousStatus,
            ReturnStatus newStatus,
            String reason,
            UUID performedByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.returnId = returnId;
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

    public UUID getReturnId() {
        return returnId;
    }

    public ReturnStatus getPreviousStatus() {
        return previousStatus;
    }

    public ReturnStatus getNewStatus() {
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
