package com.kainazi.one.marketplace.myntra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "myntra_packet_refs")
public class MyntraPacketRef {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "order_id", length = 36)
    private UUID orderId;

    @Column(name = "packet_id", nullable = false, length = 120)
    private String packetId;

    @Column(name = "tracking_number", length = 120)
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MyntraPacketStatus status;

    @Column(name = "raw_summary", length = 2000)
    private String rawSummary;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MyntraPacketRef() {
    }

    public MyntraPacketRef(
            UUID id, UUID tenantId, UUID channelConnectionId, UUID orderId, String packetId, String trackingNumber, Instant at) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.orderId = orderId;
        this.packetId = packetId;
        this.trackingNumber = trackingNumber;
        this.status = MyntraPacketStatus.REGISTERED;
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

    public String getPacketId() {
        return packetId;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public MyntraPacketStatus getStatus() {
        return status;
    }

    public String getRawSummary() {
        return rawSummary;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void attach(UUID orderId, String trackingNumber, Instant at) {
        if (orderId != null) {
            this.orderId = orderId;
        }
        if (trackingNumber != null && !trackingNumber.isBlank()) {
            this.trackingNumber = trackingNumber;
        }
        this.updatedAt = at;
    }

    /**
     * Applies a local packet event if it does not regress rank. Stale or duplicate lower-rank
     * statuses are ignored (summary may still refresh on same-status duplicates).
     *
     * @return {@code true} if the stored status changed
     */
    public boolean advance(MyntraPacketStatus next, String rawSummary, Instant at) {
        if (next == null) {
            return false;
        }
        boolean statusChanged = false;
        if (next.rank() > this.status.rank()) {
            this.status = next;
            statusChanged = true;
        } else if (next.rank() == this.status.rank() && this.status != next
                && MyntraPacketStatus.sameRankPeers(this.status).contains(next)) {
            this.status = next;
            statusChanged = true;
        }
        if (rawSummary != null) {
            this.rawSummary = rawSummary.length() > 2000 ? rawSummary.substring(0, 2000) : rawSummary;
        }
        this.updatedAt = at;
        return statusChanged;
    }
}
