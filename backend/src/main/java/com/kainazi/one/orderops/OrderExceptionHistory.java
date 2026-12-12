package com.kainazi.one.orderops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_exception_history")
public class OrderExceptionHistory {
    @Id
    @Column(length = 36, nullable = false)
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;
    @Column(name = "exception_id", nullable = false, length = 36)
    private UUID exceptionId;
    @Column(name = "from_status", length = 32)
    private String fromStatus;
    @Column(name = "to_status", nullable = false, length = 32)
    private String toStatus;
    @Column(length = 1000)
    private String note;
    @Column(name = "actor_user_id", nullable = false, length = 36)
    private UUID actorUserId;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected OrderExceptionHistory() {}

    public OrderExceptionHistory(UUID id, UUID tenantId, UUID exceptionId, String fromStatus, String toStatus, String note, UUID actorUserId, Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.exceptionId = exceptionId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.note = note;
        this.actorUserId = actorUserId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getExceptionId() { return exceptionId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getNote() { return note; }
    public UUID getActorUserId() { return actorUserId; }
    public Instant getCreatedAt() { return createdAt; }
}
