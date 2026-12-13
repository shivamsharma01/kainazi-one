package com.kainazi.one.fulfillment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class FulfillmentDtos {

    private FulfillmentDtos() {
    }

    public record CreateFulfillmentItemRequest(@NotNull UUID orderItemId, @Min(1) int quantity) {
    }

    public record CreateFulfillmentRequest(@Valid List<CreateFulfillmentItemRequest> items) {
    }

    public record PickRequest(@Min(0) int quantity) {
    }

    public record CreatePackageRequest(
            @Size(max = 40) String packageReference,
            @DecimalMin("0.000") BigDecimal weightKg,
            @DecimalMin("0.00") BigDecimal lengthCm,
            @DecimalMin("0.00") BigDecimal widthCm,
            @DecimalMin("0.00") BigDecimal heightCm) {
    }

    public record UpdatePackageRequest(
            @DecimalMin("0.000") BigDecimal weightKg,
            @DecimalMin("0.00") BigDecimal lengthCm,
            @DecimalMin("0.00") BigDecimal widthCm,
            @DecimalMin("0.00") BigDecimal heightCm) {
    }

    public record AddPackageItemRequest(@NotNull UUID fulfillmentItemId, @Min(1) int quantity) {
    }

    public record DispatchRequest(
            @Size(max = 120) String carrierName, @Size(max = 120) String trackingNumber) {
    }

    public record CancelRequest(@Size(max = 500) String reason) {
    }

    public record FulfillmentItemResponse(
            UUID id,
            UUID orderItemId,
            UUID skuId,
            UUID warehouseId,
            int requestedQuantity,
            int pickedQuantity,
            int packedQuantity,
            int dispatchedQuantity) {
    }

    public record PickTaskResponse(
            UUID id,
            UUID fulfillmentId,
            UUID fulfillmentItemId,
            UUID warehouseId,
            UUID skuId,
            int requestedQuantity,
            int pickedQuantity,
            PickTaskStatus status,
            UUID assignedUserId,
            Instant completedAt) {
    }

    public record PackageItemResponse(UUID id, UUID fulfillmentItemId, int quantity) {
    }

    public record PackageResponse(
            UUID id,
            UUID fulfillmentId,
            String packageReference,
            BigDecimal weightKg,
            BigDecimal lengthCm,
            BigDecimal widthCm,
            BigDecimal heightCm,
            PackageStatus status,
            List<PackageItemResponse> items,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ShipmentResponse(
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
            Instant updatedAt) {
    }

    public record FulfillmentResponse(
            UUID id,
            UUID tenantId,
            UUID orderId,
            String orderNumber,
            String fulfillmentNumber,
            FulfillmentStatus status,
            List<FulfillmentItemResponse> items,
            List<PickTaskResponse> pickTasks,
            List<PackageResponse> packages,
            List<ShipmentResponse> shipments,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record FulfillmentSummaryResponse(
            UUID id,
            UUID orderId,
            String orderNumber,
            String fulfillmentNumber,
            FulfillmentStatus status,
            int requestedQuantity,
            int pickedQuantity,
            int packedQuantity,
            int dispatchedQuantity,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record FulfillmentPageResponse(
            List<FulfillmentSummaryResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record StatusHistoryResponse(
            UUID id,
            FulfillmentStatus previousStatus,
            FulfillmentStatus newStatus,
            String reason,
            UUID performedByUserId,
            Instant createdAt) {
    }

    public record ShipmentPageResponse(
            List<ShipmentResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    /** Dispatched quantity for one order line, used by returns eligibility checks. */
    public record DispatchedOrderItem(
            UUID orderItemId, UUID skuId, UUID warehouseId, UUID fulfillmentId, int dispatchedQuantity) {
    }

    /** Quantities on a dispatched shipment package, mapped back to order lines. */
    public record ShipmentLine(
            UUID orderItemId,
            UUID skuId,
            UUID warehouseId,
            UUID fulfillmentId,
            UUID fulfillmentItemId,
            int quantity) {
    }
}
