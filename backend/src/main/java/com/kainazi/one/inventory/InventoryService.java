package com.kainazi.one.inventory;

import com.kainazi.one.order.OrderService;
import com.kainazi.one.product.ProductDtos;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseDtos;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    /** Inventory quantities are integer units only; inclusive upper bound for a single mutation. */
    public static final int MAX_QUANTITY = 1_000_000_000;

    public record StockSnapshot(int onHand, int reserved) {}

    private final InventoryBalanceRepository balances;
    private final InventoryMovementRepository movements;
    private final InventoryReservationRepository reservations;
    private final ProductService products;
    private final WarehouseService warehouses;
    private final OrderService orders;
    private final InventoryBalanceInitializer balanceInitializer;

    public InventoryService(
            InventoryBalanceRepository balances,
            InventoryMovementRepository movements,
            InventoryReservationRepository reservations,
            ProductService products,
            WarehouseService warehouses,
            @Lazy OrderService orders,
            InventoryBalanceInitializer balanceInitializer) {
        this.balances = balances;
        this.movements = movements;
        this.reservations = reservations;
        this.products = products;
        this.warehouses = warehouses;
        this.orders = orders;
        this.balanceInitializer = balanceInitializer;
    }

    @Transactional(readOnly = true)
    public StockSnapshot snapshot(UUID skuId, UUID warehouseId) {
        return balances
                .findByTenantIdAndSkuIdAndWarehouseId(TenantContext.tenantId(), skuId, warehouseId)
                .map(balance -> new StockSnapshot(balance.getOnHandQuantity(), balance.getReservedQuantity()))
                .orElse(new StockSnapshot(0, 0));
    }

    @Transactional(readOnly = true)
    public InventoryDtos.BalancePageResponse listBalances(UUID skuId, UUID warehouseId, int page, int size) {
        requirePage(page, size);
        UUID tenantId = TenantContext.tenantId();
        PageRequest pageable = PageRequest.of(page, size, PageSorts.desc("updatedAt"));
        Page<InventoryBalance> result;
        if (skuId != null && warehouseId != null) {
            result = balances.findByTenantIdAndSkuIdAndWarehouseId(tenantId, skuId, warehouseId, pageable);
        } else if (skuId != null) {
            result = balances.findByTenantIdAndSkuId(tenantId, skuId, pageable);
        } else if (warehouseId != null) {
            result = balances.findByTenantIdAndWarehouseId(tenantId, warehouseId, pageable);
        } else {
            result = balances.findByTenantId(tenantId, pageable);
        }
        Map<UUID, ProductDtos.SkuResponse> skuCache = new HashMap<>();
        Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache = new HashMap<>();
        return new InventoryDtos.BalancePageResponse(
                result.getContent().stream()
                        .map(balance -> toBalance(balance, skuCache, warehouseCache))
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public InventoryDtos.BalanceResponse getBalance(UUID id) {
        InventoryBalance balance = balances.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Inventory balance not found"));
        return toBalance(balance, new HashMap<>(), new HashMap<>());
    }

    /**
     * P3-8: warehouses with on-hand stock or reserved quantity must not be deactivated
     * (would strand sellable / committed inventory while inactive warehouses reject new ops).
     */
    @Transactional(readOnly = true)
    public void assertWarehouseClearForDeactivation(UUID warehouseId) {
        warehouses.get(warehouseId);
        if (balances.existsStockOrReservation(TenantContext.tenantId(), warehouseId)) {
            throw new ApiException(
                    409, "Cannot deactivate a warehouse that still holds on-hand stock or reservations");
        }
    }

    @Transactional
    public InventoryDtos.BalanceResponse receive(InventoryDtos.StockMoveRequest request) {
        return applyOnHand(
                request,
                InventoryMovementType.STOCK_IN,
                true,
                blankToNull(request.reason()),
                blankToNull(request.referenceId()),
                true);
    }

    @Transactional
    public InventoryDtos.BalanceResponse issue(InventoryDtos.StockMoveRequest request) {
        return applyOnHand(
                request,
                InventoryMovementType.STOCK_OUT,
                false,
                blankToNull(request.reason()),
                blankToNull(request.referenceId()),
                false);
    }

    @Transactional
    public InventoryDtos.BalanceResponse adjust(InventoryDtos.AdjustStockRequest request) {
        String reason = requireText(request.reason(), "Adjustment reason is required");
        if (request.direction() != InventoryMovementType.ADJUSTMENT_IN
                && request.direction() != InventoryMovementType.ADJUSTMENT_OUT) {
            throw new ApiException(400, "Adjustment direction must be ADJUSTMENT_IN or ADJUSTMENT_OUT");
        }
        boolean increase = request.direction() == InventoryMovementType.ADJUSTMENT_IN;
        return applyOnHand(
                new InventoryDtos.StockMoveRequest(
                        request.skuId(), request.warehouseId(), request.quantity(), reason, request.referenceId()),
                request.direction(),
                increase,
                reason,
                blankToNull(request.referenceId()),
                false);
    }

    @Transactional
    public InventoryDtos.ReservationResponse reserve(InventoryDtos.ReserveRequest request) {
        ProductDtos.SkuResponse sku = products.requireActiveSku(request.skuId());
        WarehouseDtos.WarehouseResponse warehouse = warehouses.requireActiveWarehouse(request.warehouseId());
        int quantity = requirePositive(request.quantity());
        String referenceId = requireText(request.referenceId(), "Reservation reference is required");
        UUID tenantId = TenantContext.tenantId();

        if (reservations.existsByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
                tenantId, sku.id(), warehouse.id(), referenceId, ReservationStatus.ACTIVE)) {
            throw new ApiException(409, "An active reservation already exists for that reference");
        }

        InventoryBalance balance = lockOrCreateBalance(tenantId, sku.id(), warehouse.id());
        if (balance.getAvailableQuantity() < quantity) {
            throw new ApiException(409, "Insufficient available stock for reservation");
        }

        Instant now = Instant.now();
        int reservedBefore = balance.getReservedQuantity();
        int onHandBefore = balance.getOnHandQuantity();
        try {
            balance.applyReservedDelta(quantity, now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        balances.save(balance);

        InventoryReservation reservation = reservations.save(new InventoryReservation(
                UUID.randomUUID(),
                tenantId,
                sku.id(),
                warehouse.id(),
                balance.getId(),
                referenceId,
                quantity,
                ReservationStatus.ACTIVE,
                now,
                now));

        recordMovement(
                balance,
                InventoryMovementType.RESERVATION,
                quantity,
                onHandBefore,
                balance.getOnHandQuantity(),
                reservedBefore,
                balance.getReservedQuantity(),
                blankToNull(request.reason()),
                referenceId);

        return toReservation(reservation);
    }

    @Transactional
    public InventoryDtos.ReservationResponse release(InventoryDtos.ReleaseReservationRequest request) {
        // Ownership only — release must work after SKU archive or warehouse deactivation.
        ProductDtos.SkuResponse sku = products.getSku(request.skuId());
        WarehouseDtos.WarehouseResponse warehouse = warehouses.get(request.warehouseId());
        String referenceId = requireText(request.referenceId(), "Reservation reference is required");
        UUID tenantId = TenantContext.tenantId();
        assertManualReleaseAllowed(tenantId, referenceId);

        return releaseLocked(tenantId, sku.id(), warehouse.id(), referenceId, blankToNull(request.reason()));
    }

    @Transactional
    public List<InventoryDtos.ReservationResponse> releaseAllForReference(String referenceId, String reason) {
        String ref = requireText(referenceId, "Reservation reference is required");
        List<InventoryReservation> active = reservations.findByTenantIdAndReferenceIdAndStatus(
                TenantContext.tenantId(), ref, ReservationStatus.ACTIVE);
        // Deterministic lock order across SKUs/warehouses.
        List<InventoryReservation> ordered = active.stream()
                .sorted(Comparator.comparing(InventoryReservation::getSkuId)
                        .thenComparing(InventoryReservation::getWarehouseId))
                .toList();
        String releaseReason = blankToNull(reason);
        return ordered.stream()
                .map(reservation -> releaseLocked(
                        reservation.getTenantId(),
                        reservation.getSkuId(),
                        reservation.getWarehouseId(),
                        reservation.getReferenceId(),
                        releaseReason))
                .toList();
    }

    /**
     * Releases a portion of an order-owned ACTIVE reservation back to available stock.
     * Used for short-pick shortfall and fulfillment cancellation of undispicked quantity.
     */
    @Transactional
    public InventoryDtos.ReservationResponse releaseQuantity(
            UUID skuId, UUID warehouseId, String referenceId, int quantity, String reason) {
        ProductDtos.SkuResponse sku = products.getSku(skuId);
        WarehouseDtos.WarehouseResponse warehouse = warehouses.get(warehouseId);
        String ref = requireText(referenceId, "Reservation reference is required");
        int releaseQty = requirePositive(quantity);
        return releaseQuantityLocked(
                TenantContext.tenantId(), sku.id(), warehouse.id(), ref, releaseQty, blankToNull(reason));
    }

    /**
     * Ensures an ACTIVE reservation for {@code referenceId} covers at least {@code requiredQuantity}.
     * Increases the existing reservation or creates one when absent. Fails with 409 when stock is insufficient.
     */
    @Transactional
    public InventoryDtos.ReservationResponse ensureReservedQuantity(
            UUID skuId, UUID warehouseId, String referenceId, int requiredQuantity, String reason) {
        ProductDtos.SkuResponse sku = products.requireActiveSku(skuId);
        WarehouseDtos.WarehouseResponse warehouse = warehouses.requireActiveWarehouse(warehouseId);
        String ref = requireText(referenceId, "Reservation reference is required");
        int required = requirePositive(requiredQuantity);
        UUID tenantId = TenantContext.tenantId();

        InventoryBalance balance = lockOrCreateBalance(tenantId, sku.id(), warehouse.id());
        InventoryReservation reservation = reservations
                .findActiveForUpdate(tenantId, sku.id(), warehouse.id(), ref, ReservationStatus.ACTIVE)
                .orElse(null);

        Instant now = Instant.now();
        int reservedBefore = balance.getReservedQuantity();
        int onHandBefore = balance.getOnHandQuantity();

        if (reservation == null) {
            if (balance.getAvailableQuantity() < required) {
                throw new ApiException(409, "Insufficient available stock for reservation");
            }
            try {
                balance.applyReservedDelta(required, now);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(409, ex.getMessage());
            }
            balances.save(balance);
            reservation = reservations.save(new InventoryReservation(
                    UUID.randomUUID(),
                    tenantId,
                    sku.id(),
                    warehouse.id(),
                    balance.getId(),
                    ref,
                    required,
                    ReservationStatus.ACTIVE,
                    now,
                    now));
            recordMovement(
                    balance,
                    InventoryMovementType.RESERVATION,
                    required,
                    onHandBefore,
                    balance.getOnHandQuantity(),
                    reservedBefore,
                    balance.getReservedQuantity(),
                    blankToNull(reason),
                    ref);
            return toReservation(reservation);
        }

        int current = reservation.getQuantity();
        if (current >= required) {
            return toReservation(reservation);
        }
        int delta = required - current;
        if (balance.getAvailableQuantity() < delta) {
            throw new ApiException(409, "Insufficient available stock for reservation");
        }
        try {
            balance.applyReservedDelta(delta, now);
            reservation.increaseQuantity(delta, now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        balances.save(balance);
        reservations.save(reservation);
        recordMovement(
                balance,
                InventoryMovementType.RESERVATION,
                delta,
                onHandBefore,
                balance.getOnHandQuantity(),
                reservedBefore,
                balance.getReservedQuantity(),
                blankToNull(reason),
                ref);
        return toReservation(reservation);
    }

    private InventoryDtos.ReservationResponse releaseQuantityLocked(
            UUID tenantId,
            UUID skuId,
            UUID warehouseId,
            String referenceId,
            int releaseQty,
            String reason) {
        InventoryBalance balance = balances
                .findForUpdate(tenantId, skuId, warehouseId)
                .orElseThrow(() -> new ApiException(404, "Inventory balance not found"));
        InventoryReservation reservation = reservations
                .findActiveForUpdate(tenantId, skuId, warehouseId, referenceId, ReservationStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(409, "Active reservation is no longer available"));

        Instant now = Instant.now();
        int reservedBefore = balance.getReservedQuantity();
        int onHandBefore = balance.getOnHandQuantity();
        if (releaseQty > reservation.getQuantity() || releaseQty > balance.getReservedQuantity()) {
            throw new ApiException(409, "Cannot release more than the outstanding reserved quantity");
        }
        try {
            balance.applyReservedDelta(-releaseQty, now);
            reservation.releaseQuantity(releaseQty, now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        balances.save(balance);
        reservations.save(reservation);

        recordMovement(
                balance,
                InventoryMovementType.RESERVATION_RELEASE,
                releaseQty,
                onHandBefore,
                balance.getOnHandQuantity(),
                reservedBefore,
                balance.getReservedQuantity(),
                reason,
                reservation.getReferenceId());

        return toReservation(reservation);
    }

    @Transactional(readOnly = true)
    public List<InventoryDtos.ReservationResponse> listActiveReservationsForReference(String referenceId) {
        String ref = requireText(referenceId, "Reservation reference is required");
        return reservations
                .findByTenantIdAndReferenceIdAndStatus(TenantContext.tenantId(), ref, ReservationStatus.ACTIVE)
                .stream()
                .map(this::toReservation)
                .toList();
    }

    /**
     * Restocks sellable on-hand inventory for an approved return disposition.
     * Only CUSTOMER_RETURN and RTO_RESTOCK movement types are allowed.
     * Archived SKUs are allowed (previously sold stock returning). Idempotent on
     * {@code (movementType, referenceId)} — duplicate calls do not double-apply stock.
     */
    @Transactional
    public InventoryDtos.BalanceResponse restock(InventoryDtos.RestockRequest request) {
        if (request.movementType() != InventoryMovementType.CUSTOMER_RETURN
                && request.movementType() != InventoryMovementType.RTO_RESTOCK) {
            throw new ApiException(400, "Restock movement type must be CUSTOMER_RETURN or RTO_RESTOCK");
        }
        String referenceId = requireText(request.referenceId(), "Restock reference is required");
        return applyOnHand(
                new InventoryDtos.StockMoveRequest(
                        request.skuId(),
                        request.warehouseId(),
                        request.quantity(),
                        blankToNull(request.reason()),
                        referenceId),
                request.movementType(),
                true,
                blankToNull(request.reason()),
                referenceId,
                false,
                true,
                true);
    }

    /**
     * Permanently reduces sellable on-hand for damaged/quarantine/write-off workflows.
     * Allowed for archived SKUs. Idempotent on {@code referenceId}.
     */
    @Transactional
    public InventoryDtos.BalanceResponse writeOff(InventoryDtos.WriteOffRequest request) {
        String referenceId = requireText(request.referenceId(), "Write-off reference is required");
        String reason = requireText(request.reason(), "Write-off reason is required");
        return applyOnHand(
                new InventoryDtos.StockMoveRequest(
                        request.skuId(),
                        request.warehouseId(),
                        request.quantity(),
                        reason,
                        referenceId),
                InventoryMovementType.WRITE_OFF,
                false,
                reason,
                referenceId,
                false,
                true,
                true);
    }

    /**
     * Atomically consumes reserved stock for an order reference: reduces reserved and on-hand together,
     * records ORDER_DEDUCTION, and never releases consumed quantity back to available.
     */
    @Transactional
    public InventoryDtos.BalanceResponse consumeReservation(InventoryDtos.ConsumeReservationRequest request) {
        ProductDtos.SkuResponse sku = products.getSku(request.skuId());
        WarehouseDtos.WarehouseResponse warehouse = warehouses.get(request.warehouseId());
        int quantity = requirePositive(request.quantity());
        String referenceId = requireText(request.referenceId(), "Reservation reference is required");
        UUID tenantId = TenantContext.tenantId();

        // Lock order: balance first, then reservation. Re-read reservation under lock.
        InventoryBalance balance = balances
                .findForUpdate(tenantId, sku.id(), warehouse.id())
                .orElseThrow(() -> new ApiException(404, "Inventory balance not found"));
        InventoryReservation reservation = reservations
                .findActiveForUpdate(tenantId, sku.id(), warehouse.id(), referenceId, ReservationStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(409, "Active reservation is no longer available"));

        Instant now = Instant.now();
        int onHandBefore = balance.getOnHandQuantity();
        int reservedBefore = balance.getReservedQuantity();
        try {
            balance.applyOrderDeduction(quantity, now);
            reservation.consume(quantity, now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        balances.save(balance);
        reservations.save(reservation);

        String movementRef = blankToNull(request.movementReferenceId());
        if (movementRef == null) {
            movementRef = referenceId;
        }
        recordMovement(
                balance,
                InventoryMovementType.ORDER_DEDUCTION,
                quantity,
                onHandBefore,
                balance.getOnHandQuantity(),
                reservedBefore,
                balance.getReservedQuantity(),
                blankToNull(request.reason()),
                movementRef);

        Map<UUID, ProductDtos.SkuResponse> skuCache = new HashMap<>();
        skuCache.put(sku.id(), sku);
        Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache = new HashMap<>();
        warehouseCache.put(warehouse.id(), warehouse);
        return toBalance(balance, skuCache, warehouseCache);
    }

    private InventoryDtos.ReservationResponse releaseLocked(
            UUID tenantId, UUID skuId, UUID warehouseId, String referenceId, String reason) {
        // Lock order: balance first, then reservation. Re-read reservation under lock.
        InventoryBalance balance = balances
                .findForUpdate(tenantId, skuId, warehouseId)
                .orElseThrow(() -> new ApiException(404, "Inventory balance not found"));
        InventoryReservation reservation = reservations
                .findActiveForUpdate(tenantId, skuId, warehouseId, referenceId, ReservationStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(409, "Active reservation is no longer available"));

        Instant now = Instant.now();
        int reservedBefore = balance.getReservedQuantity();
        int onHandBefore = balance.getOnHandQuantity();
        int releaseQty = reservation.getQuantity();
        if (releaseQty > balance.getReservedQuantity()) {
            throw new ApiException(409, "Cannot release more than the outstanding reserved quantity");
        }
        try {
            balance.applyReservedDelta(-releaseQty, now);
            reservation.release(now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        balances.save(balance);
        reservations.save(reservation);

        recordMovement(
                balance,
                InventoryMovementType.RESERVATION_RELEASE,
                releaseQty,
                onHandBefore,
                balance.getOnHandQuantity(),
                reservedBefore,
                balance.getReservedQuantity(),
                reason,
                reservation.getReferenceId());

        return toReservation(reservation);
    }

    private void assertManualReleaseAllowed(UUID tenantId, String referenceId) {
        try {
            UUID maybeOrderId = UUID.fromString(referenceId);
            if (orders.exists(maybeOrderId)) {
                throw new ApiException(
                        409, "Order-owned reservations must be released through order cancellation");
            }
        } catch (IllegalArgumentException ignored) {
            // Non-UUID references are treated as manual reservation keys.
        }
    }

    @Transactional(readOnly = true)
    public InventoryDtos.MovementPageResponse listMovements(
            UUID skuId, UUID warehouseId, InventoryMovementType movementType, String referenceId, int page, int size) {
        requirePage(page, size);
        Page<InventoryMovement> result = movements.search(
                TenantContext.tenantId(),
                skuId,
                warehouseId,
                movementType,
                normalizeQuery(referenceId),
                PageRequest.of(page, size, PageSorts.desc("createdAt")));
        Map<UUID, ProductDtos.SkuResponse> skuCache = new HashMap<>();
        Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache = new HashMap<>();
        return new InventoryDtos.MovementPageResponse(
                result.getContent().stream()
                        .map(movement -> toMovement(movement, skuCache, warehouseCache))
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    private InventoryDtos.BalanceResponse applyOnHand(
            InventoryDtos.StockMoveRequest request,
            InventoryMovementType type,
            boolean increase,
            String reason,
            String referenceId,
            boolean allowOpeningStock) {
        return applyOnHand(request, type, increase, reason, referenceId, allowOpeningStock, false, false);
    }

    private InventoryDtos.BalanceResponse applyOnHand(
            InventoryDtos.StockMoveRequest request,
            InventoryMovementType type,
            boolean increase,
            String reason,
            String referenceId,
            boolean allowOpeningStock,
            boolean allowArchivedSku,
            boolean idempotentByReference) {
        ProductDtos.SkuResponse sku =
                allowArchivedSku ? products.getSku(request.skuId()) : products.requireActiveSku(request.skuId());
        WarehouseDtos.WarehouseResponse warehouse = warehouses.requireActiveWarehouse(request.warehouseId());
        int quantity = requirePositive(request.quantity());
        UUID tenantId = TenantContext.tenantId();

        InventoryBalance balance = lockOrCreateBalance(tenantId, sku.id(), warehouse.id());
        if (idempotentByReference
                && referenceId != null
                && movements.existsByTenantIdAndMovementTypeAndReferenceId(tenantId, type, referenceId)) {
            Map<UUID, ProductDtos.SkuResponse> skuCache = new HashMap<>();
            skuCache.put(sku.id(), sku);
            Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache = new HashMap<>();
            warehouseCache.put(warehouse.id(), warehouse);
            return toBalance(balance, skuCache, warehouseCache);
        }

        Instant now = Instant.now();
        int onHandBefore = balance.getOnHandQuantity();
        int reservedBefore = balance.getReservedQuantity();
        InventoryMovementType recordedType = type;
        if (allowOpeningStock && increase && onHandBefore == 0 && reservedBefore == 0) {
            recordedType = InventoryMovementType.OPENING_STOCK;
        }
        try {
            balance.applyOnHandDelta(increase ? quantity : -quantity, now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        balances.save(balance);
        recordMovement(
                balance,
                recordedType,
                quantity,
                onHandBefore,
                balance.getOnHandQuantity(),
                reservedBefore,
                balance.getReservedQuantity(),
                reason,
                referenceId);
        Map<UUID, ProductDtos.SkuResponse> skuCache = new HashMap<>();
        skuCache.put(sku.id(), sku);
        Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache = new HashMap<>();
        warehouseCache.put(warehouse.id(), warehouse);
        return toBalance(balance, skuCache, warehouseCache);
    }

    private InventoryBalance lockOrCreateBalance(UUID tenantId, UUID skuId, UUID warehouseId) {
        // Insert-if-absent commits in REQUIRES_NEW, then this TX locks the row for update.
        balanceInitializer.ensureExists(tenantId, skuId, warehouseId);
        return balances.findForUpdate(tenantId, skuId, warehouseId)
                .orElseThrow(() -> new ApiException(409, "Could not create inventory balance"));
    }

    private void recordMovement(
            InventoryBalance balance,
            InventoryMovementType type,
            int quantity,
            int onHandBefore,
            int onHandAfter,
            int reservedBefore,
            int reservedAfter,
            String reason,
            String referenceId) {
        movements.save(new InventoryMovement(
                UUID.randomUUID(),
                balance.getTenantId(),
                balance.getSkuId(),
                balance.getWarehouseId(),
                balance.getId(),
                type,
                quantity,
                onHandBefore,
                onHandAfter,
                reservedBefore,
                reservedAfter,
                reason,
                referenceId,
                TenantContext.userId(),
                Instant.now()));
    }

    private InventoryDtos.BalanceResponse toBalance(
            InventoryBalance balance,
            Map<UUID, ProductDtos.SkuResponse> skuCache,
            Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache) {
        ProductDtos.SkuResponse sku = skuCache.computeIfAbsent(balance.getSkuId(), products::getSku);
        WarehouseDtos.WarehouseResponse warehouse =
                warehouseCache.computeIfAbsent(balance.getWarehouseId(), warehouses::get);
        return new InventoryDtos.BalanceResponse(
                balance.getId(),
                balance.getTenantId(),
                balance.getSkuId(),
                sku.sellerSkuCode(),
                balance.getWarehouseId(),
                warehouse.code(),
                warehouse.name(),
                balance.getOnHandQuantity(),
                balance.getReservedQuantity(),
                balance.getAvailableQuantity(),
                balance.getCreatedAt(),
                balance.getUpdatedAt());
    }

    private InventoryDtos.MovementResponse toMovement(
            InventoryMovement movement,
            Map<UUID, ProductDtos.SkuResponse> skuCache,
            Map<UUID, WarehouseDtos.WarehouseResponse> warehouseCache) {
        ProductDtos.SkuResponse sku = skuCache.computeIfAbsent(movement.getSkuId(), products::getSku);
        WarehouseDtos.WarehouseResponse warehouse =
                warehouseCache.computeIfAbsent(movement.getWarehouseId(), warehouses::get);
        return new InventoryDtos.MovementResponse(
                movement.getId(),
                movement.getTenantId(),
                movement.getSkuId(),
                sku.sellerSkuCode(),
                movement.getWarehouseId(),
                warehouse.code(),
                movement.getBalanceId(),
                movement.getMovementType(),
                movement.getQuantity(),
                movement.getOnHandBefore(),
                movement.getOnHandAfter(),
                movement.getReservedBefore(),
                movement.getReservedAfter(),
                movement.getReason(),
                movement.getReferenceId(),
                movement.getPerformedByUserId(),
                movement.getCreatedAt());
    }

    private InventoryDtos.ReservationResponse toReservation(InventoryReservation reservation) {
        return new InventoryDtos.ReservationResponse(
                reservation.getId(),
                reservation.getTenantId(),
                reservation.getSkuId(),
                reservation.getWarehouseId(),
                reservation.getBalanceId(),
                reservation.getReferenceId(),
                reservation.getQuantity(),
                reservation.getStatus(),
                reservation.getCreatedAt(),
                reservation.getUpdatedAt());
    }

    private void requirePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
    }

    private int requirePositive(int quantity) {
        if (quantity < 1) {
            throw new ApiException(400, "Quantity must be at least 1");
        }
        if (quantity > MAX_QUANTITY) {
            throw new ApiException(400, "Quantity exceeds maximum supported value of " + MAX_QUANTITY);
        }
        return quantity;
    }

    private String requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new ApiException(400, message);
        }
        return value.trim();
    }

    private String normalizeQuery(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
