package com.kainazi.one.shipping;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipment_labels")
public class ShipmentLabel {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "shipment_id", nullable = false, length = 36)
    private UUID shipmentId;

    @Column(name = "content_type", nullable = false, length = 80)
    private String contentType;

    @Column(name = "file_name", nullable = false, length = 160)
    private String fileName;

    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(name = "byte_size", nullable = false)
    private int byteSize;

    @Column(name = "provider_code", length = 32)
    private String providerCode;

    @Column(name = "booking_version", nullable = false)
    private int bookingVersion;

    @Column(name = "created_by_user_id", nullable = false, length = 36)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ShipmentLabel() {
    }

    public ShipmentLabel(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            String contentType,
            String fileName,
            String storageKey,
            int byteSize,
            String providerCode,
            int bookingVersion,
            UUID createdByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.shipmentId = shipmentId;
        this.contentType = contentType;
        this.fileName = fileName;
        this.storageKey = storageKey;
        this.byteSize = byteSize;
        this.providerCode = providerCode;
        this.bookingVersion = bookingVersion;
        this.createdByUserId = createdByUserId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getShipmentId() { return shipmentId; }
    public String getContentType() { return contentType; }
    public String getFileName() { return fileName; }
    public String getStorageKey() { return storageKey; }
    public int getByteSize() { return byteSize; }
    public String getProviderCode() { return providerCode; }
    public int getBookingVersion() { return bookingVersion; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
}
