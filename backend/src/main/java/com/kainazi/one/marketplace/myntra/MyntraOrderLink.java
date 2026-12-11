package com.kainazi.one.marketplace.myntra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Explicit link between an internal order and a Myntra sellerOrderId. Never created from assumed payloads. */
@Entity
@Table(name = "myntra_order_links")
public class MyntraOrderLink {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "order_id", nullable = false, length = 36)
    private UUID orderId;

    @Column(name = "seller_order_id", nullable = false, length = 120)
    private String sellerOrderId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MyntraOrderLink() {
    }

    public MyntraOrderLink(
            UUID id, UUID tenantId, UUID channelConnectionId, UUID orderId, String sellerOrderId, Instant at) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.orderId = orderId;
        this.sellerOrderId = sellerOrderId;
        this.createdAt = at;
        this.updatedAt = at;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getChannelConnectionId() {
        return channelConnectionId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getSellerOrderId() {
        return sellerOrderId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
