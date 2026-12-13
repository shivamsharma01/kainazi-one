package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import com.kainazi.one.order.OrderDtos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class MarketplaceDtos {

    private MarketplaceDtos() {
    }

    public record UpsertCredentialsRequest(
            @NotNull ChannelAuthType authType,
            @NotBlank @Size(max = 4000) String credentialsJson,
            Instant tokenExpiresAt,
            @Size(max = 40) String integrationVersion) {
    }

    public record AdapterInfoResponse(
            String marketplaceCode,
            String integrationVersion,
            String authenticationType,
            Set<MarketplaceCapability> capabilities) {
    }

    public record SyncOperationResponse(
            UUID id,
            UUID channelConnectionId,
            String marketplaceCode,
            SyncOperationType operationType,
            SyncDirection direction,
            String status,
            String correlationId,
            String idempotencyKey,
            int attemptCount,
            Instant startedAt,
            Instant completedAt,
            String lastErrorCode,
            String lastErrorMessage,
            String resultSummary,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SyncAttemptResponse(
            UUID id,
            UUID syncOperationId,
            int attemptNumber,
            String status,
            Instant startedAt,
            Instant completedAt,
            String errorCode,
            String errorMessage,
            String responseSummary) {
    }

    public record SyncPageResponse(
            List<SyncOperationResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record InboundEventResponse(
            UUID id,
            UUID channelConnectionId,
            String marketplaceCode,
            String eventType,
            String externalEventId,
            String externalResourceId,
            Instant receivedAt,
            InboundEventStatus processingStatus,
            String processingError,
            UUID syncOperationId,
            Instant processedAt,
            Instant createdAt,
            boolean replayEligible) {
    }

    public record InboundEventPageResponse(
            List<InboundEventResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record ImportOrderRequest(@NotBlank @Size(max = 120) String externalOrderId) {
    }

    public record ImportOrderResponse(SyncOperationResponse sync, OrderDtos.OrderResponse order) {
    }

    public record PushInventoryItemRequest(
            @NotBlank String externalSkuId, @NotBlank String externalWarehouseId, int availableQuantity) {
    }

    public record PushInventoryRequest(
            @NotEmpty List<@Valid PushInventoryItemRequest> items, @Size(max = 160) String idempotencyKey) {
    }

    public record PushFulfillmentRequest(
            @NotBlank String externalOrderId,
            @NotBlank String status,
            @Size(max = 120) String trackingNumber,
            @Size(max = 120) String carrierName,
            @Size(max = 160) String idempotencyKey) {
    }

    public record MockAddress(
            @NotBlank String line1,
            String line2,
            @NotBlank String city,
            @NotBlank String state,
            @NotBlank String postalCode,
            @NotBlank String country) {
    }

    public record MockSeedOrderItem(
            @NotBlank String externalSkuId,
            @NotBlank String externalWarehouseId,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal discount,
            BigDecimal tax) {
    }

    public record MockSeedOrderRequest(
            @NotBlank String externalOrderId,
            Instant orderDate,
            @NotBlank String customerName,
            String customerEmail,
            String customerPhone,
            @NotNull @Valid MockAddress shippingAddress,
            String currency,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            String notes,
            @NotEmpty List<@Valid MockSeedOrderItem> items) {
    }

    public record MockInboundEventRequest(
            @NotBlank String eventType,
            @NotBlank String externalEventId,
            String externalResourceId,
            String sanitizedPayload,
            Instant receivedAt) {
    }
}
