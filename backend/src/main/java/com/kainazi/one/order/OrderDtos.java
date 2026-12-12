package com.kainazi.one.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record AddressDto(
            @NotBlank @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 20) String postalCode,
            @NotBlank @Size(max = 100) String country) {
    }

    public record OptionalAddressDto(
            @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 20) String postalCode,
            @Size(max = 100) String country) {
    }

    public record CreateOrderItemRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) int quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice,
            @DecimalMin("0.00") BigDecimal discount,
            @DecimalMin("0.00") BigDecimal tax,
            @Size(max = 120) String externalLineId) {
        public CreateOrderItemRequest(
                UUID skuId,
                UUID warehouseId,
                int quantity,
                BigDecimal unitPrice,
                BigDecimal discount,
                BigDecimal tax) {
            this(skuId, warehouseId, quantity, unitPrice, discount, tax, null);
        }
    }

    public record CreateOrderRequest(
            @NotNull UUID channelConnectionId,
            @Size(max = 120) String externalOrderId,
            Instant orderDate,
            @NotBlank @Size(max = 160) String customerName,
            @Size(max = 255) String customerEmail,
            @Size(max = 40) String customerPhone,
            @NotNull @Valid AddressDto shippingAddress,
            @Valid OptionalAddressDto billingAddress,
            @Size(min = 3, max = 3) String currency,
            @DecimalMin("0.00") BigDecimal discountAmount,
            @DecimalMin("0.00") BigDecimal taxAmount,
            @DecimalMin("0.00") BigDecimal shippingAmount,
            @Size(max = 1000) String notes,
            @NotEmpty @Valid List<CreateOrderItemRequest> items) {
    }

    public record TransitionRequest(@Size(max = 500) String reason) {
    }

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record BulkActionRequest(
            @NotEmpty List<UUID> orderIds,
            @NotNull OrderBulkAction action,
            @Size(max = 500) String reason,
            UUID warehouseId,
            UUID batchId) {
        public BulkActionRequest(List<UUID> orderIds, OrderBulkAction action, String reason) {
            this(orderIds, action, reason, null, null);
        }
    }

    public record OrderItemResponse(
            UUID id,
            UUID skuId,
            UUID warehouseId,
            String sellerSkuCode,
            String productName,
            String externalLineId,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal discount,
            BigDecimal tax,
            BigDecimal lineTotal,
            Instant createdAt) {
    }

    public record AddressResponse(
            String line1, String line2, String city, String state, String postalCode, String country) {
    }

    public record ReservationSummary(UUID skuId, UUID warehouseId, int quantity, String status) {
    }

    public record OrderResponse(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String channelDisplayName,
            String externalOrderId,
            String internalOrderNumber,
            OrderSource orderSource,
            OrderStatus status,
            Instant orderDate,
            String customerName,
            String customerEmail,
            String customerPhone,
            AddressResponse shippingAddress,
            AddressResponse billingAddress,
            String currency,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            String notes,
            Instant slaDeadline,
            List<OrderItemResponse> items,
            List<ReservationSummary> reservations,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record OrderSummaryResponse(
            UUID id,
            UUID channelConnectionId,
            String channelDisplayName,
            String channelType,
            String externalOrderId,
            String internalOrderNumber,
            OrderSource orderSource,
            OrderStatus status,
            Instant orderDate,
            String customerName,
            String currency,
            BigDecimal totalAmount,
            int itemCount,
            UUID warehouseId,
            String warehouseName,
            String fulfillmentStatus,
            Instant slaDeadline,
            String slaState,
            boolean exceptionOpen,
            UUID batchId,
            String batchNumber,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record OrderPageResponse(
            List<OrderSummaryResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record StatusHistoryResponse(
            UUID id,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String reason,
            UUID performedByUserId,
            Instant createdAt) {
    }

    public record BulkActionItemResult(
            UUID orderId, boolean success, boolean eligible, String message, OrderStatus status, String exportLine) {
        public BulkActionItemResult(UUID orderId, boolean success, String message, OrderStatus status) {
            this(orderId, success, success, message, status, null);
        }
    }

    public record BulkActionResponse(List<BulkActionItemResult> results, String exportCsv) {
        public BulkActionResponse(List<BulkActionItemResult> results) {
            this(results, null);
        }
    }

    public record BulkPreviewRequest(
            @NotEmpty List<UUID> orderIds, @NotNull OrderBulkAction action, UUID warehouseId, UUID batchId) {
    }

    public record BulkPreviewItem(UUID orderId, boolean eligible, String reason, OrderStatus status) {
    }

    public record BulkPreviewResponse(List<BulkPreviewItem> items, int eligibleCount, int ineligibleCount) {
    }
}
