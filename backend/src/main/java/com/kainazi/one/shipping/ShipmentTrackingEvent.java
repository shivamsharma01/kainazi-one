package com.kainazi.one.shipping;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipment_tracking_events")
public class ShipmentTrackingEvent {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "shipment_id", nullable = false, length = 36)
    private UUID shipmentId;

    @Column(name = "provider_event_id", length = 120)
    private String providerEventId;

    @Column(name = "provider_status", length = 80)
    private String providerStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TrackingStatus status;

    @Column(length = 500)
    private String description;

    @Column(length = 160)
    private String location;

    @Column(name = "event_at", nullable = false)
    private Instant eventAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TrackingEventSource source;

    @Column(name = "created_by_user_id", length = 36)
    private UUID createdByUserId;

    protected ShipmentTrackingEvent() {
    }

    public ShipmentTrackingEvent(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            String providerEventId,
            String providerStatus,
            TrackingStatus status,
            String description,
            String location,
            Instant eventAt,
            Instant receivedAt,
            TrackingEventSource source,
            UUID createdByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.shipmentId = shipmentId;
        this.providerEventId = providerEventId;
        this.providerStatus = providerStatus;
        this.status = status;
        this.description = description;
        this.location = location;
        this.eventAt = eventAt;
        this.receivedAt = receivedAt;
        this.source = source;
        this.createdByUserId = createdByUserId;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getShipmentId() { return shipmentId; }
    public String getProviderEventId() { return providerEventId; }
    public String getProviderStatus() { return providerStatus; }
    public TrackingStatus getStatus() { return status; }
    public String getDescription() { return description; }
    public String getLocation() { return location; }
    public Instant getEventAt() { return eventAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public TrackingEventSource getSource() { return source; }
    public UUID getCreatedByUserId() { return createdByUserId; }
}
