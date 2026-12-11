package com.kainazi.one.shipping.provider;

import java.util.List;
import java.util.UUID;

public final class CourierCommands {

    private CourierCommands() {
    }

    public record CourierBookingCommand(
            UUID tenantId,
            UUID shipmentId,
            String shipmentReference,
            String serviceLevel,
            String destinationName,
            String destinationLine1,
            String destinationCity,
            String destinationState,
            String destinationPostalCode,
            String destinationCountry,
            String credentialsJson) {
    }

    public record CourierBookingResult(
            boolean success,
            String providerBookingReference,
            String trackingNumber,
            String carrierName,
            String errorMessage) {
    }

    public record CourierCancelCommand(
            UUID tenantId,
            UUID shipmentId,
            String providerBookingReference,
            String trackingNumber,
            String credentialsJson) {
    }

    public record CourierLabelCommand(
            UUID tenantId,
            UUID shipmentId,
            String providerBookingReference,
            String trackingNumber,
            String credentialsJson) {
    }

    public record CourierLabelResult(boolean success, byte[] pdfBytes, String fileName, String errorMessage) {
    }

    public record CourierTrackCommand(
            UUID tenantId,
            UUID shipmentId,
            String providerBookingReference,
            String trackingNumber,
            String credentialsJson) {
    }

    public record CourierTrackingUpdate(
            String providerEventId,
            String providerStatus,
            String normalizedStatus,
            String description,
            String location,
            java.time.Instant eventAt) {
    }

    public record CourierWebhookPayload(UUID tenantId, UUID shipmentId, List<CourierTrackingUpdate> events) {
    }
}
