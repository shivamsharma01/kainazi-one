package com.kainazi.one.inventory;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/api/inventory/balances")
    public InventoryDtos.BalancePageResponse listBalances(
            @RequestParam(required = false) UUID skuId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return inventoryService.listBalances(skuId, warehouseId, page, size);
    }

    @GetMapping("/api/inventory/balances/{id}")
    public InventoryDtos.BalanceResponse getBalance(@PathVariable UUID id) {
        return inventoryService.getBalance(id);
    }

    @GetMapping("/api/inventory/skus/{skuId}/balances")
    public InventoryDtos.BalancePageResponse listSkuBalances(
            @PathVariable UUID skuId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return inventoryService.listBalances(skuId, null, page, size);
    }

    @GetMapping("/api/inventory/warehouses/{warehouseId}/balances")
    public InventoryDtos.BalancePageResponse listWarehouseBalances(
            @PathVariable UUID warehouseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return inventoryService.listBalances(null, warehouseId, page, size);
    }

    @PostMapping("/api/inventory/receive")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDtos.BalanceResponse receive(@Valid @RequestBody InventoryDtos.StockMoveRequest request) {
        return inventoryService.receive(request);
    }

    @PostMapping("/api/inventory/issue")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDtos.BalanceResponse issue(@Valid @RequestBody InventoryDtos.StockMoveRequest request) {
        return inventoryService.issue(request);
    }

    @PostMapping("/api/inventory/adjust")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDtos.BalanceResponse adjust(@Valid @RequestBody InventoryDtos.AdjustStockRequest request) {
        return inventoryService.adjust(request);
    }

    @PostMapping("/api/inventory/write-off")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDtos.BalanceResponse writeOff(@Valid @RequestBody InventoryDtos.WriteOffRequest request) {
        return inventoryService.writeOff(request);
    }

    @PostMapping("/api/inventory/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    public InventoryDtos.ReservationResponse reserve(@Valid @RequestBody InventoryDtos.ReserveRequest request) {
        return inventoryService.reserve(request);
    }

    @PostMapping("/api/inventory/reservations/release")
    public InventoryDtos.ReservationResponse release(
            @Valid @RequestBody InventoryDtos.ReleaseReservationRequest request) {
        return inventoryService.release(request);
    }

    @GetMapping("/api/inventory/movements")
    public InventoryDtos.MovementPageResponse listMovements(
            @RequestParam(required = false) UUID skuId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) InventoryMovementType movementType,
            @RequestParam(required = false) String referenceId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return inventoryService.listMovements(skuId, warehouseId, movementType, referenceId, page, size);
    }
}
