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
@Table(name = "shipping_provider_requests")
public class ShippingProviderRequest {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "shipment_id", nullable = false, length = 36)
    private UUID shipmentId;

    @Column(name = "courier_config_id", length = 36)
    private UUID courierConfigId;

    @Column(name = "provider_code", nullable = false, length = 32)
    private String providerCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ShippingOperation operation;

    @Column(name = "idempotency_key", nullable = false, length = 120)
    private String idempotencyKey;

    @Column(name = "request_payload", length = 2000)
    private String requestPayload;

    @Column(name = "response_payload", length = 2000)
    private String responsePayload;

    @Column(nullable = false)
    private boolean success;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ShippingProviderRequest() {
    }

    public ShippingProviderRequest(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            UUID courierConfigId,
            String providerCode,
            ShippingOperation operation,
            String idempotencyKey,
            String requestPayload,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.shipmentId = shipmentId;
        this.courierConfigId = courierConfigId;
        this.providerCode = providerCode;
        this.operation = operation;
        this.idempotencyKey = idempotencyKey;
        this.requestPayload = requestPayload;
        this.success = false;
        this.attemptCount = 1;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getShipmentId() { return shipmentId; }
    public UUID getCourierConfigId() { return courierConfigId; }
    public String getProviderCode() { return providerCode; }
    public ShippingOperation getOperation() { return operation; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestPayload() { return requestPayload; }
    public String getResponsePayload() { return responsePayload; }
    public boolean isSuccess() { return success; }
    public String getErrorMessage() { return errorMessage; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markSuccess(String responsePayload, Instant updatedAt) {
        this.success = true;
        this.responsePayload = responsePayload;
        this.errorMessage = null;
        this.updatedAt = updatedAt;
    }

    public void markFailure(String errorMessage, Instant updatedAt) {
        this.success = false;
        this.errorMessage = errorMessage;
        this.attemptCount = this.attemptCount + 1;
        this.updatedAt = updatedAt;
    }
}
