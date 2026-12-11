package com.kainazi.one.marketplace.adapter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Provider-independent marketplace DTOs. Adapters convert marketplace-specific
 * payloads into these types before leaving the adapter boundary.
 */
public final class MarketplaceModels {

    private MarketplaceModels() {
    }

    public record AuthResult(boolean success, Instant tokenExpiresAt, String errorCode, String errorMessage) {
    }

    public record NormalizedAddress(
            String line1, String line2, String city, String state, String postalCode, String country) {
    }

    public record NormalizedOrderItem(
            String externalSkuId,
            String externalWarehouseId,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal discount,
            BigDecimal tax) {
    }

    public record NormalizedOrder(
            String externalOrderId,
            Instant orderDate,
            String customerName,
            String customerEmail,
            String customerPhone,
            NormalizedAddress shippingAddress,
            String currency,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            String notes,
            List<NormalizedOrderItem> items) {
    }

    public record InventoryUpdate(String externalSkuId, String externalWarehouseId, int availableQuantity) {
    }

    public record FulfillmentUpdate(
            String externalOrderId, String status, String trackingNumber, String carrierName) {
    }

    public record ShipmentUpdate(
            String externalOrderId, String trackingNumber, String carrierName, String status) {
    }

    public record OutboundResult(boolean success, boolean retryable, String errorCode, String errorMessage) {
    }

    public record InboundEventEnvelope(
            UUID channelConnectionId,
            String marketplaceCode,
            String eventType,
            String externalEventId,
            String externalResourceId,
            String sanitizedPayload,
            Instant receivedAt) {
    }
}
