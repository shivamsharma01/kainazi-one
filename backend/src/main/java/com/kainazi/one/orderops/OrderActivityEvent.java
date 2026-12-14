package com.kainazi.one.orderops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_activity_events")
public class OrderActivityEvent {
    @Id
    @Column(length = 36, nullable = false)
    private UUID id;
    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;
    @Column(name = "order_id", length = 36)
    private UUID orderId;
    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;
    @Column(name = "actor_user_id", length = 36)
    private UUID actorUserId;
    @Column(name = "metadata_json", length = 2000)
    private String metadataJson;
    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected OrderActivityEvent() {}

    public OrderActivityEvent(
            UUID id,
            UUID tenantId,
            UUID orderId,
            String eventType,
            UUID actorUserId,
            String metadataJson,
            String idempotencyKey,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderId = orderId;
        this.eventType = eventType;
        this.actorUserId = actorUserId;
        this.metadataJson = metadataJson;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getOrderId() { return orderId; }
    public String getEventType() { return eventType; }
    public UUID getActorUserId() { return actorUserId; }
    public String getMetadataJson() { return metadataJson; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}
