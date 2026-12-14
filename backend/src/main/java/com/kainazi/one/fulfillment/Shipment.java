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

    @Column(name = "booking_status", nullable = false, length = 32)
    private String bookingStatus;

    @Column(name = "courier_config_id", length = 36)
    private UUID courierConfigId;

    @Column(name = "provider_code", length = 32)
    private String providerCode;

    @Column(name = "provider_booking_reference", length = 120)
    private String providerBookingReference;

    @Column(name = "booked_at")
    private Instant bookedAt;

    @Column(name = "booking_error", length = 500)
    private String bookingError;

    @Column(name = "booking_version", nullable = false)
    private int bookingVersion;

    @Column(name = "dispatched_at", nullable = false)
    private Instant dispatchedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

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
        this.bookingStatus = "NOT_BOOKED";
        this.bookingVersion = 0;
        this.dispatchedAt = dispatchedAt;
        this.createdAt = dispatchedAt;
        this.updatedAt = dispatchedAt;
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

    public String getBookingStatus() {
        return bookingStatus;
    }

    public UUID getCourierConfigId() {
        return courierConfigId;
    }

    public String getProviderCode() {
        return providerCode;
    }

    public String getProviderBookingReference() {
        return providerBookingReference;
    }

    public Instant getBookedAt() {
        return bookedAt;
    }

    public String getBookingError() {
        return bookingError;
    }

    public Instant getDispatchedAt() {
        return dispatchedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markBookingPending(UUID courierConfigId, String providerCode, Instant at) {
        this.bookingStatus = "PENDING";
        this.courierConfigId = courierConfigId;
        this.providerCode = providerCode;
        this.bookingError = null;
        this.updatedAt = at;
    }

    public int getBookingVersion() {
        return bookingVersion;
    }

    public void applyBookingSuccess(
            UUID courierConfigId,
            String providerCode,
            String providerBookingReference,
            String trackingNumber,
            String carrierName,
            Instant at) {
        this.bookingStatus = "BOOKED";
        this.courierConfigId = courierConfigId;
        this.providerCode = providerCode;
        this.providerBookingReference = providerBookingReference;
        this.trackingNumber = trackingNumber;
        if (carrierName != null && !carrierName.isBlank()) {
            this.carrierName = carrierName;
        }
        this.bookedAt = at;
        this.bookingError = null;
        this.bookingVersion = this.bookingVersion + 1;
        this.status = "BOOKED";
        this.updatedAt = at;
    }

    public void applyBookingFailure(String error, Instant at) {
        this.bookingStatus = "FAILED";
        this.bookingError = error;
        this.updatedAt = at;
    }

    /** Records a provider error without changing booking status (cancel/label/track failures). */
    public void recordProviderError(String error, Instant at) {
        this.bookingError = error;
        this.updatedAt = at;
    }

    public void cancelBooking(Instant at) {
        this.bookingStatus = "CANCELLED";
        this.status = "CANCELLED";
        this.updatedAt = at;
    }

    /** Clears courier booking so a new book can proceed after cancel or failure cleanup. */
    public void resetBookingForRebook(Instant at) {
        this.bookingStatus = "NOT_BOOKED";
        this.providerBookingReference = null;
        this.bookingError = null;
        this.bookedAt = null;
        this.updatedAt = at;
    }

    public void applyLogisticsStatus(String status, Instant at) {
        this.status = status;
        this.updatedAt = at;
    }

    public void applyManualBooking(String trackingNumber, String carrierName, Instant at) {
        this.bookingStatus = "BOOKED";
        this.providerCode = "MANUAL";
        this.providerBookingReference = "MANUAL-" + this.shipmentReference;
        this.trackingNumber = trackingNumber;
        this.carrierName = carrierName;
        this.bookedAt = at;
        this.bookingError = null;
        this.bookingVersion = this.bookingVersion + 1;
        this.status = "BOOKED";
        this.updatedAt = at;
    }
}
