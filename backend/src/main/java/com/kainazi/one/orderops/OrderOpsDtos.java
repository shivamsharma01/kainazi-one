package com.kainazi.one.orderops;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderOpsDtos {

    private OrderOpsDtos() {
    }

    public record CreateBatchRequest(@NotNull UUID warehouseId) {
    }

    public record BatchOrderIdsRequest(@NotNull List<UUID> orderIds) {
    }

    public record BatchResponse(
            UUID id,
            String batchNumber,
            UUID warehouseId,
            String warehouseName,
            BatchStatus status,
            UUID createdByUserId,
            int orderCount,
            Instant createdAt,
            Instant updatedAt,
            Instant completedAt) {
    }

    public record BatchPageResponse(List<BatchResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record BatchDetailResponse(BatchResponse batch, List<BatchMemberResponse> orders) {
    }

    public record BatchMemberResponse(
            UUID orderId, String internalOrderNumber, String externalOrderId, String status, Instant addedAt) {
    }

    public record PicklistLine(
            UUID skuId,
            String sellerSkuCode,
            String productName,
            int totalQuantity,
            int orderCount,
            List<String> orderReferences,
            String pickStatus) {
    }

    public record PicklistResponse(
            UUID batchId, String batchNumber, UUID warehouseId, String warehouseName, List<PicklistLine> lines) {
    }

    public record CreateExceptionRequest(
            UUID orderId,
            UUID channelConnectionId,
            @NotNull OrderExceptionType exceptionType,
            @NotBlank @Size(max = 1000) String description) {
    }

    public record ResolveExceptionRequest(@Size(max = 1000) String note) {
    }

    public record ExceptionResponse(
            UUID id,
            UUID orderId,
            UUID channelConnectionId,
            OrderExceptionType exceptionType,
            String description,
            String sourceReference,
            ExceptionStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant resolvedAt,
            UUID resolvedByUserId) {
    }

    public record WorkQueueItem(String key, String label, long count, String href, String nextAction) {
    }

    public record WorkQueuesResponse(List<WorkQueueItem> queues) {
    }

    public record ExceptionHistoryResponse(
            UUID id, String fromStatus, String toStatus, String note, UUID actorUserId, Instant createdAt) {
    }

    public record ExceptionDetailResponse(ExceptionResponse exception, List<ExceptionHistoryResponse> history) {
    }

    public record ExceptionPageResponse(
            List<ExceptionResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record ActivityResponse(
            UUID id, UUID orderId, String eventType, UUID actorUserId, String metadataJson, Instant createdAt) {
    }

    public record OpsOrderDetailResponse(
            com.kainazi.one.order.OrderDtos.OrderResponse order,
            List<ActivityResponse> timeline,
            List<ExceptionResponse> openExceptions,
            UUID batchId,
            String batchNumber,
            String fulfillmentStatus) {
    }
}
