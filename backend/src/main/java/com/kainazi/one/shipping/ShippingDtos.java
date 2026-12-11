package com.kainazi.one.shipping;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class ShippingDtos {

    private ShippingDtos() {
    }

    public record CreateCourierConfigRequest(
            @NotNull CourierProviderCode providerCode,
            @NotBlank @Size(max = 120) String displayName,
            @NotNull CourierEnvironment environment,
            Set<CourierCapability> capabilities,
            @Size(max = 4000) String credentialsJson) {
    }

    public record UpdateCourierConfigRequest(
            @NotBlank @Size(max = 120) String displayName,
            @NotNull CourierConfigStatus status,
            @NotNull CourierEnvironment environment,
            Set<CourierCapability> capabilities,
            @Size(max = 4000) String credentialsJson) {
    }

    public record CourierConfigResponse(
            UUID id,
            CourierProviderCode providerCode,
            String displayName,
            CourierConfigStatus status,
            CourierEnvironment environment,
            Set<CourierCapability> capabilities,
            boolean credentialsConfigured,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record BookShipmentRequest(
            @NotNull UUID courierConfigId,
            @Size(max = 120) String idempotencyKey,
            @Size(max = 80) String serviceLevel) {
    }

    public record ManualBookRequest(
            @NotBlank @Size(max = 120) String trackingNumber,
            @Size(max = 120) String carrierName,
            @Size(max = 120) String idempotencyKey) {
    }

    public record ManualTrackingRequest(
            @NotNull TrackingStatus status,
            @Size(max = 500) String description,
            @Size(max = 160) String location,
            Instant eventAt) {
    }

    public record LabelResponse(
            UUID id,
            UUID shipmentId,
            String contentType,
            String fileName,
            int byteSize,
            String providerCode,
            Instant createdAt) {
    }

    public record TrackingEventResponse(
            UUID id,
            UUID shipmentId,
            String providerEventId,
            String providerStatus,
            TrackingStatus status,
            String description,
            String location,
            Instant eventAt,
            Instant receivedAt,
            TrackingEventSource source) {
    }

    public record ShipmentShippingResponse(
            UUID id,
            UUID fulfillmentId,
            UUID packageId,
            String shipmentReference,
            String carrierName,
            String trackingNumber,
            String status,
            String bookingStatus,
            UUID courierConfigId,
            String providerCode,
            String providerBookingReference,
            Instant bookedAt,
            String bookingError,
            Instant dispatchedAt,
            Instant createdAt,
            Instant updatedAt,
            List<LabelResponse> labels,
            List<TrackingEventResponse> trackingEvents) {
    }

    public record MockWebhookEvent(
            String providerEventId,
            String providerStatus,
            String status,
            String description,
            String location,
            Instant eventAt) {
    }

    public record MockWebhookRequest(
            @NotNull UUID tenantId, @NotNull UUID shipmentId, @NotNull List<MockWebhookEvent> events) {
    }
}
