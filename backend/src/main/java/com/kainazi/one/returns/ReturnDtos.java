package com.kainazi.one.returns;

import com.kainazi.one.inventory.InventoryDtos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ReturnDtos {

    private ReturnDtos() {
    }

    public record CreateReturnItemRequest(
            @NotNull UUID orderItemId,
            @Min(1) int quantity,
            @Size(max = 500) String reason) {
    }

    public record CreateCustomerReturnRequest(
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 1000) String notes,
            UUID fulfillmentId,
            @NotEmpty @Valid List<CreateReturnItemRequest> items) {
    }

    public record CreateRtoRequest(
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 1000) String notes,
            @Valid List<CreateReturnItemRequest> items) {
    }

    public record TransitionRequest(@Size(max = 500) String reason) {
    }

    public record RejectRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {
    }

    public record ReceiveItemRequest(@NotNull UUID returnItemId, @Min(0) int receivedQuantity) {
    }

    public record ReceiveRequest(
            @NotNull UUID receivingWarehouseId, @NotEmpty @Valid List<ReceiveItemRequest> items) {
    }

    public record InspectItemRequest(
            @NotNull UUID returnItemId,
            @Min(0) int acceptedQuantity,
            @Min(0) int rejectedQuantity,
            @NotNull ReturnDisposition disposition,
            @Min(0) int restockQuantity,
            @Size(max = 1000) String inspectionNotes,
            UUID receivingWarehouseId) {
    }

    public record InspectRequest(@NotEmpty @Valid List<InspectItemRequest> items) {
    }

    public record ReturnItemResponse(
            UUID id,
            UUID orderItemId,
            UUID skuId,
            UUID warehouseId,
            UUID receivingWarehouseId,
            int requestedQuantity,
            int receivedQuantity,
            int acceptedQuantity,
            int rejectedQuantity,
            int restockedQuantity,
            String reason,
            String inspectionNotes,
            ReturnDisposition disposition,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ReturnSummaryResponse(
            UUID id,
            UUID orderId,
            String orderNumber,
            String returnNumber,
            ReturnType returnType,
            ReturnStatus status,
            String reason,
            UUID fulfillmentId,
            UUID shipmentId,
            int requestedQuantity,
            int receivedQuantity,
            int restockedQuantity,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ReturnResponse(
            UUID id,
            UUID tenantId,
            UUID orderId,
            String orderNumber,
            String returnNumber,
            ReturnType returnType,
            ReturnStatus status,
            String reason,
            String notes,
            UUID fulfillmentId,
            UUID shipmentId,
            List<ReturnItemResponse> items,
            List<InventoryDtos.MovementResponse> inventoryMovements,
            Instant createdAt,
            Instant updatedAt,
            Instant receivedAt,
            Instant completedAt) {
    }

    public record ReturnPageResponse(
            List<ReturnSummaryResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record StatusHistoryResponse(
            UUID id,
            ReturnStatus previousStatus,
            ReturnStatus newStatus,
            String reason,
            UUID performedByUserId,
            Instant createdAt) {
    }

    public record EligibilityItemResponse(
            UUID orderItemId,
            UUID skuId,
            UUID warehouseId,
            int orderedQuantity,
            int dispatchedQuantity,
            int alreadyReturnedQuantity,
            int eligibleQuantity) {
    }

    public record EligibilityResponse(UUID orderId, String orderNumber, List<EligibilityItemResponse> items) {
    }
}
