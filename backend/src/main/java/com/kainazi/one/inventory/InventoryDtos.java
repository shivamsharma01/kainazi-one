package com.kainazi.one.inventory;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record BalanceResponse(
            UUID id,
            UUID tenantId,
            UUID skuId,
            String sellerSkuCode,
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            int onHandQuantity,
            int reservedQuantity,
            int availableQuantity,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record BalancePageResponse(
            List<BalanceResponse> items, int page, int size, long totalItems, int totalPages) {
    }

    public record StockMoveRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(InventoryService.MAX_QUANTITY) int quantity,
            @Size(max = 500) String reason,
            @Size(max = 120) String referenceId) {
    }

    public record AdjustStockRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(InventoryService.MAX_QUANTITY) int quantity,
            @NotNull InventoryMovementType direction,
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 120) String referenceId) {
    }

    public record ReserveRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(InventoryService.MAX_QUANTITY) int quantity,
            @NotBlank @Size(max = 120) String referenceId,
            @Size(max = 500) String reason) {
    }

    public record ReleaseReservationRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @NotBlank @Size(max = 120) String referenceId,
            @Size(max = 500) String reason) {
    }

    public record ConsumeReservationRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(InventoryService.MAX_QUANTITY) int quantity,
            @NotBlank @Size(max = 120) String referenceId,
            @Size(max = 120) String movementReferenceId,
            @Size(max = 500) String reason) {
    }

    public record RestockRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(InventoryService.MAX_QUANTITY) int quantity,
            @NotNull InventoryMovementType movementType,
            @NotBlank @Size(max = 120) String referenceId,
            @Size(max = 500) String reason) {
    }

    public record WriteOffRequest(
            @NotNull UUID skuId,
            @NotNull UUID warehouseId,
            @Min(1) @Max(InventoryService.MAX_QUANTITY) int quantity,
            @NotBlank @Size(max = 120) String referenceId,
            @NotBlank @Size(max = 500) String reason) {
    }

    public record ReservationResponse(
            UUID id,
            UUID tenantId,
            UUID skuId,
            UUID warehouseId,
            UUID balanceId,
            String referenceId,
            int quantity,
            ReservationStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record MovementResponse(
            UUID id,
            UUID tenantId,
            UUID skuId,
            String sellerSkuCode,
            UUID warehouseId,
            String warehouseCode,
            UUID balanceId,
            InventoryMovementType movementType,
            int quantity,
            int onHandBefore,
            int onHandAfter,
            int reservedBefore,
            int reservedAfter,
            String reason,
            String referenceId,
            UUID performedByUserId,
            Instant createdAt) {
    }

    public record MovementPageResponse(
            List<MovementResponse> items, int page, int size, long totalItems, int totalPages) {
    }
}
