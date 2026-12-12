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
@Table(name = "order_exceptions")
public class OrderExceptionEntity {
    @Id
    @Column(length = 36, nullable = false)
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;
    @Column(name = "order_id", length = 36)
    private UUID orderId;
    @Column(name = "channel_connection_id", length = 36)
    private UUID channelConnectionId;
    @Enumerated(EnumType.STRING)
    @Column(name = "exception_type", nullable = false, length = 64)
    private OrderExceptionType exceptionType;
    @Column(nullable = false, length = 1000)
    private String description;
    @Column(name = "source_reference", length = 160)
    private String sourceReference;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ExceptionStatus status;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "resolved_at")
    private Instant resolvedAt;
    @Column(name = "resolved_by_user_id", length = 36)
    private UUID resolvedByUserId;

    protected OrderExceptionEntity() {}

    public OrderExceptionEntity(UUID id, UUID tenantId, UUID orderId, UUID channelConnectionId, OrderExceptionType exceptionType, String description, Instant now) {
        this(id, tenantId, orderId, channelConnectionId, exceptionType, description, null, now);
    }

    public OrderExceptionEntity(
            UUID id,
            UUID tenantId,
            UUID orderId,
            UUID channelConnectionId,
            OrderExceptionType exceptionType,
            String description,
            String sourceReference,
            Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderId = orderId;
        this.channelConnectionId = channelConnectionId;
        this.exceptionType = exceptionType;
        this.description = description;
        this.sourceReference = sourceReference;
        this.status = ExceptionStatus.OPEN;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getOrderId() { return orderId; }
    public UUID getChannelConnectionId() { return channelConnectionId; }
    public OrderExceptionType getExceptionType() { return exceptionType; }
    public String getDescription() { return description; }
    public String getSourceReference() { return sourceReference; }
    public ExceptionStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public UUID getResolvedByUserId() { return resolvedByUserId; }

    public void resolve(UUID userId, Instant now) {
        this.status = ExceptionStatus.RESOLVED;
        this.resolvedByUserId = userId;
        this.resolvedAt = now;
        this.updatedAt = now;
    }
}
