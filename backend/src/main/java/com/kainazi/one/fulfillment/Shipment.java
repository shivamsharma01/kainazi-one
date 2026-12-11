package com.kainazi.one.fulfillment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipments")
public class Shipment {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "fulfillment_id", nullable = false, length = 36)
    private UUID fulfillmentId;

    @Column(name = "package_id", nullable = false, length = 36)
    private UUID packageId;

    @Column(name = "shipment_reference", nullable = false, length = 40)
    private String shipmentReference;

    @Column(name = "carrier_name", length = 120)
    private String carrierName;

    @Column(name = "tracking_number", length = 120)
    private String trackingNumber;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "dispatched_at", nullable = false)
    private Instant dispatchedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Shipment() {
    }

    public Shipment(
            UUID id,
            UUID tenantId,
            UUID fulfillmentId,
            UUID packageId,
            String shipmentReference,
            String carrierName,
            String trackingNumber,
            Instant dispatchedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.fulfillmentId = fulfillmentId;
        this.packageId = packageId;
        this.shipmentReference = shipmentReference;
        this.carrierName = carrierName;
        this.trackingNumber = trackingNumber;
        this.status = "DISPATCHED";
        this.dispatchedAt = dispatchedAt;
        this.createdAt = dispatchedAt;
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

    public UUID getPackageId() {
        return packageId;
    }

    public String getShipmentReference() {
        return shipmentReference;
    }

    public String getCarrierName() {
        return carrierName;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public String getStatus() {
        return status;
    }

    public Instant getDispatchedAt() {
        return dispatchedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
