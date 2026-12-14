package com.kainazi.one.fulfillment;

import com.kainazi.one.inventory.InventoryDtos;
import com.kainazi.one.inventory.InventoryLockKeys;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.order.OrderStatus;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentService {

    private final FulfillmentRepository fulfillments;
    private final FulfillmentItemRepository items;
    private final PickTaskRepository pickTasks;
    private final FulfillmentPackageRepository packages;
    private final PackageItemRepository packageItems;
    private final ShipmentRepository shipments;
    private final FulfillmentStatusHistoryRepository history;
    private final OrderService orders;
    private final InventoryService inventory;
    private final EntityManager entityManager;

    public FulfillmentService(
            FulfillmentRepository fulfillments,
            FulfillmentItemRepository items,
            PickTaskRepository pickTasks,
            FulfillmentPackageRepository packages,
            PackageItemRepository packageItems,
            ShipmentRepository shipments,
            FulfillmentStatusHistoryRepository history,
            @Lazy OrderService orders,
            InventoryService inventory,
            EntityManager entityManager) {
        this.fulfillments = fulfillments;
        this.items = items;
        this.pickTasks = pickTasks;
        this.packages = packages;
        this.packageItems = packageItems;
        this.shipments = shipments;
        this.history = history;
        this.entityManager = entityManager;
        this.orders = orders;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public FulfillmentDtos.FulfillmentPageResponse list(
            String q, FulfillmentStatus status, UUID orderId, UUID warehouseId, int page, int size) {
        requirePage(page, size);
        Page<Fulfillment> result = fulfillments.search(
                TenantContext.tenantId(),
                normalize(q),
                status,
                orderId,
                warehouseId,
                PageRequest.of(page, size, PageSorts.desc("createdAt")));
        List<Fulfillment> pageRows = result.getContent();
        List<UUID> fulfillmentIds = pageRows.stream().map(Fulfillment::getId).toList();
        Map<UUID, String> orderNumbers = orders.internalNumbersForOrders(
                pageRows.stream().map(Fulfillment::getOrderId).distinct().toList());
        Map<UUID, List<FulfillmentItem>> itemsByFulfillment = new HashMap<>();
        if (!fulfillmentIds.isEmpty()) {
            for (FulfillmentItem item :
                    items.findByTenantIdAndFulfillmentIdIn(TenantContext.tenantId(), fulfillmentIds)) {
                itemsByFulfillment.computeIfAbsent(item.getFulfillmentId(), ignored -> new ArrayList<>()).add(item);
            }
        }
        List<FulfillmentDtos.FulfillmentSummaryResponse> summaries = new ArrayList<>();
        for (Fulfillment fulfillment : pageRows) {
            summaries.add(toSummary(
                    fulfillment,
                    itemsByFulfillment.getOrDefault(fulfillment.getId(), List.of()),
                    orderNumbers.get(fulfillment.getOrderId())));
        }
        return new FulfillmentDtos.FulfillmentPageResponse(
                summaries, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    /**
     * P3-8: open (non-cancelled, non-dispatched) fulfillments referencing a warehouse block
     * warehouse deactivation so pick/pack work is not stranded on an inactive location.
     */
    @Transactional(readOnly = true)
    public void assertNoOpenFulfillmentWork(UUID warehouseId) {
        if (fulfillments.existsOpenWorkForWarehouse(TenantContext.tenantId(), warehouseId)) {
            throw new ApiException(409, "Cannot deactivate a warehouse with open fulfillment work");
        }
    }

    @Transactional(readOnly = true)
    public FulfillmentDtos.FulfillmentResponse get(UUID id) {
        return toDetail(requireFulfillment(id));
    }

    @Transactional
    public FulfillmentDtos.FulfillmentResponse create(UUID orderId, FulfillmentDtos.CreateFulfillmentRequest request) {
        OrderDtos.OrderResponse order = orders.requireFulfillableOrder(orderId);
        UUID tenantId = TenantContext.tenantId();
        Instant now = Instant.now();
        UUID fulfillmentId = UUID.randomUUID();

        Map<UUID, OrderDtos.OrderItemResponse> orderItems = new HashMap<>();
        for (OrderDtos.OrderItemResponse item : order.items()) {
            orderItems.put(item.id(), item);
        }

        List<FulfillmentDtos.CreateFulfillmentItemRequest> requested = request == null || request.items() == null
                ? List.of()
                : request.items();
        if (requested.isEmpty()) {
            List<FulfillmentDtos.CreateFulfillmentItemRequest> defaults = new ArrayList<>();
            for (OrderDtos.OrderItemResponse item : order.items()) {
                int remaining = item.quantity() - items.sumRequestedForOrderItem(tenantId, item.id());
                if (remaining > 0) {
                    defaults.add(new FulfillmentDtos.CreateFulfillmentItemRequest(item.id(), remaining));
                }
            }
            requested = defaults;
        }
        if (requested.isEmpty()) {
            throw new ApiException(409, "No outstanding order quantities remain to fulfill");
        }

        List<FulfillmentItem> createdItems = new ArrayList<>();
        List<PickTask> createdTasks = new ArrayList<>();
        Map<String, Integer> newDemandBySkuWh = new HashMap<>();
        for (FulfillmentDtos.CreateFulfillmentItemRequest line : requested) {
            OrderDtos.OrderItemResponse orderItem = orderItems.get(line.orderItemId());
            if (orderItem == null) {
                throw new ApiException(404, "Order item not found");
            }
            if (line.quantity() < 1) {
                throw new ApiException(400, "Fulfillment quantity must be at least 1");
            }
            int already = items.sumRequestedForOrderItem(tenantId, orderItem.id());
            int remaining = orderItem.quantity() - already;
            if (line.quantity() > remaining) {
                throw new ApiException(409, "Fulfillment quantity exceeds outstanding order quantity");
            }
            FulfillmentItem item = new FulfillmentItem(
                    UUID.randomUUID(),
                    tenantId,
                    fulfillmentId,
                    orderItem.id(),
                    orderItem.skuId(),
                    orderItem.warehouseId(),
                    line.quantity(),
                    now);
            createdItems.add(item);
            createdTasks.add(new PickTask(
                    UUID.randomUUID(),
                    tenantId,
                    fulfillmentId,
                    item.getId(),
                    item.getWarehouseId(),
                    item.getSkuId(),
                    item.getRequestedQuantity(),
                    now));
            String key = skuWarehouseKey(item.getSkuId(), item.getWarehouseId());
            newDemandBySkuWh.merge(key, line.quantity(), Integer::sum);
        }

        String orderRef = orders.reservationReference(order.id());
        List<Map.Entry<String, Integer>> reservationOrder = newDemandBySkuWh.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .toList();
        for (Map.Entry<String, Integer> entry : reservationOrder) {
            FulfillmentItem sample = createdItems.stream()
                    .filter(i -> skuWarehouseKey(i.getSkuId(), i.getWarehouseId()).equals(entry.getKey()))
                    .findFirst()
                    .orElseThrow();
            int held = heldUndispickedForOrderSkuWarehouse(tenantId, order.id(), sample.getSkuId(), sample.getWarehouseId());
            int required = held + entry.getValue();
            inventory.ensureReservedQuantity(
                    sample.getSkuId(),
                    sample.getWarehouseId(),
                    orderRef,
                    required,
                    "Fulfillment reservation for " + order.internalOrderNumber());
        }

        Fulfillment fulfillment = new Fulfillment(
                fulfillmentId,
                tenantId,
                order.id(),
                nextNumber(tenantId, "FF"),
                FulfillmentStatus.CREATED,
                TenantContext.userId(),
                now,
                now);
        fulfillments.save(fulfillment);
        items.saveAll(createdItems);
        pickTasks.saveAll(createdTasks);
        recordHistory(fulfillment, null, FulfillmentStatus.CREATED, "Fulfillment created", now);
        // Only CONFIRMED → PROCESSING on the first fulfillment. Later waves must not call markProcessing
        // (it rejects non-CONFIRMED and blocked second fulfillments — audit F-03).
        if (order.status() == OrderStatus.CONFIRMED) {
            orders.markProcessing(order.id(), "Fulfillment " + fulfillment.getFulfillmentNumber() + " created");
        }
        return toDetail(fulfillment);
    }

    @Transactional(readOnly = true)
    public List<FulfillmentDtos.PickTaskResponse> listPickTasks(UUID fulfillmentId, UUID warehouseId) {
        requireFulfillment(fulfillmentId);
        List<PickTask> tasks = warehouseId == null
                ? pickTasks.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillmentId, TenantContext.tenantId())
                : pickTasks.findByTenantIdAndFulfillmentIdAndWarehouseId(
                        TenantContext.tenantId(), fulfillmentId, warehouseId);
        return tasks.stream().map(this::toPickTask).toList();
    }

    @Transactional
    public FulfillmentDtos.PickTaskResponse pick(UUID pickTaskId, FulfillmentDtos.PickRequest request) {
        PickTask task = pickTasks
                .findByIdAndTenantId(pickTaskId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Pick task not found"));
        Fulfillment fulfillment = requireOpenFulfillment(task.getFulfillmentId());
        Instant now = Instant.now();
        if (fulfillment.getStatus() == FulfillmentStatus.CREATED) {
            transition(fulfillment, FulfillmentStatus.PICKING, "Picking started", now);
        } else if (fulfillment.getStatus() != FulfillmentStatus.PICKING) {
            throw new ApiException(409, "Fulfillment is not open for picking");
        }
        try {
            task.recordPick(request.quantity(), TenantContext.userId(), now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(400, ex.getMessage());
        }
        pickTasks.save(task);
        return toPickTask(task);
    }

    @Transactional
    public FulfillmentDtos.PickTaskResponse completePick(UUID pickTaskId) {
        PickTask task = pickTasks
                .findByIdAndTenantId(pickTaskId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Pick task not found"));
        // Lock order first, then refresh+lock the already-loaded pick task. Hibernate will
        // otherwise keep the pre-lock IN_PROGRESS snapshot even after a FOR UPDATE SELECT.
        Fulfillment fulfillment = requireOpenFulfillment(task.getFulfillmentId());
        entityManager.refresh(task, LockModeType.PESSIMISTIC_WRITE);
        Instant now = Instant.now();
        if (task.getStatus() == PickTaskStatus.COMPLETED || task.getStatus() == PickTaskStatus.SHORT) {
            throw new ApiException(409, "Pick task is already completed");
        }
        try {
            task.complete(now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(400, ex.getMessage());
        }
        pickTasks.save(task);

        FulfillmentItem item = items.findByIdAndTenantId(task.getFulfillmentItemId(), TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Fulfillment item not found"));
        try {
            item.setPickedQuantity(task.getPickedQuantity(), now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(400, ex.getMessage());
        }
        // Short-pick (F-04): release unpicked qty from the order reservation and free outstanding for a later wave.
        int shortfall = item.clampRequestedToPicked(now);
        items.save(item);
        if (shortfall > 0) {
            inventory.releaseQuantity(
                    item.getSkuId(),
                    item.getWarehouseId(),
                    orders.reservationReference(fulfillment.getOrderId()),
                    shortfall,
                    "Short pick release for pick task " + task.getId());
        }

        List<PickTask> allTasks =
                pickTasks.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), TenantContext.tenantId());
        boolean allDone = allTasks.stream()
                .allMatch(t -> t.getStatus() == PickTaskStatus.COMPLETED || t.getStatus() == PickTaskStatus.SHORT);
        if (allDone) {
            transition(fulfillment, FulfillmentStatus.PICKED, "Picking completed", now);
        } else if (fulfillment.getStatus() == FulfillmentStatus.CREATED) {
            transition(fulfillment, FulfillmentStatus.PICKING, "Picking in progress", now);
        }
        return toPickTask(task);
    }

    /**
     * Cancels one fulfillment without cancelling the sales order. Releases undispicked reservation held
     * by this fulfillment so later waves can re-reserve available stock. Does not change on-hand stock
     * (no physical restock movement); available rises only because reserved quantity falls.
     */
    @Transactional
    public FulfillmentDtos.FulfillmentResponse cancel(UUID fulfillmentId, FulfillmentDtos.CancelRequest request) {
        Fulfillment fulfillment = requireFulfillment(fulfillmentId);
        if (fulfillment.getStatus() == FulfillmentStatus.CANCELLED) {
            return toDetail(fulfillment);
        }
        if (fulfillment.getStatus() == FulfillmentStatus.DISPATCHED) {
            throw new ApiException(409, "Dispatched fulfillments cannot be cancelled");
        }
        // Order lock before inventory releases — same direction as confirm/dispatch (P2-4).
        orders.requireActiveForFulfillmentWork(fulfillment.getOrderId());
        UUID tenantId = TenantContext.tenantId();
        List<FulfillmentItem> fulfillmentItems =
                items.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillmentId, tenantId);
        if (fulfillmentItems.stream().anyMatch(item -> item.getDispatchedQuantity() > 0)) {
            throw new ApiException(409, "Fulfillment has dispatched quantity and cannot be cancelled");
        }

        Instant now = Instant.now();
        String orderRef = orders.reservationReference(fulfillment.getOrderId());
        List<FulfillmentItem> releaseOrder = fulfillmentItems.stream()
                .sorted(java.util.Comparator.comparing(
                        (FulfillmentItem item) -> InventoryLockKeys.of(item.getSkuId(), item.getWarehouseId()),
                        InventoryLockKeys.ORDER))
                .toList();
        for (FulfillmentItem item : releaseOrder) {
            int toRelease = item.undispickedRequested();
            if (toRelease > 0) {
                inventory.releaseQuantity(
                        item.getSkuId(),
                        item.getWarehouseId(),
                        orderRef,
                        toRelease,
                        "Fulfillment cancelled");
            }
        }

        String reason = request == null || request.reason() == null || request.reason().isBlank()
                ? "Fulfillment cancelled"
                : request.reason().trim();
        transition(fulfillment, FulfillmentStatus.CANCELLED, reason, now);

        OrderDtos.OrderResponse order = orders.get(fulfillment.getOrderId());
        int ordered = order.items().stream().mapToInt(OrderDtos.OrderItemResponse::quantity).sum();
        int dispatched = items.sumDispatchedForOrder(tenantId, order.id());
        orders.syncFulfillmentProgress(order.id(), ordered, dispatched);

        return toDetail(fulfillment);
    }

    @Transactional
    public FulfillmentDtos.PackageResponse createPackage(UUID fulfillmentId, FulfillmentDtos.CreatePackageRequest request) {
        Fulfillment fulfillment = requireOpenFulfillment(fulfillmentId);
        if (fulfillment.getStatus() != FulfillmentStatus.PICKED
                && fulfillment.getStatus() != FulfillmentStatus.PACKING
                && fulfillment.getStatus() != FulfillmentStatus.PACKED) {
            throw new ApiException(409, "Fulfillment must be picked before packing");
        }
        boolean hasPackable = items
                .findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillmentId, TenantContext.tenantId())
                .stream()
                .anyMatch(item -> item.remainingPackable() > 0);
        if (!hasPackable) {
            throw new ApiException(409, "No remaining picked quantity is available to pack");
        }
        Instant now = Instant.now();
        if (fulfillment.getStatus() == FulfillmentStatus.PICKED) {
            transition(fulfillment, FulfillmentStatus.PACKING, "Packing started", now);
        }
        String reference = request.packageReference() == null || request.packageReference().isBlank()
                ? truncatePackageReference(nextNumber(TenantContext.tenantId(), "PKG"))
                : request.packageReference().trim();
        if (reference.isBlank()) {
            throw new ApiException(400, "Package reference is required");
        }
        if (reference.length() > 40) {
            throw new ApiException(400, "Package reference must be at most 40 characters");
        }
        if (packages.existsByFulfillmentIdAndPackageReference(fulfillmentId, reference)) {
            throw new ApiException(409, "Package reference already exists for this fulfillment");
        }
        FulfillmentPackage pkg = new FulfillmentPackage(
                UUID.randomUUID(), TenantContext.tenantId(), fulfillmentId, reference, now);
        try {
            pkg.updateDimensions(
                    request.weightKg(), request.lengthCm(), request.widthCm(), request.heightCm(), now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(400, ex.getMessage());
        }
        packages.save(pkg);
        return toPackage(pkg, List.of());
    }

    @Transactional(readOnly = true)
    public List<FulfillmentDtos.PackageResponse> listPackages(UUID fulfillmentId) {
        requireFulfillment(fulfillmentId);
        return packages.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillmentId, TenantContext.tenantId())
                .stream()
                .map(pkg -> toPackage(
                        pkg, packageItems.findByPackageIdAndTenantId(pkg.getId(), TenantContext.tenantId())))
                .toList();
    }

    @Transactional
    public FulfillmentDtos.PackageResponse updatePackage(UUID packageId, FulfillmentDtos.UpdatePackageRequest request) {
        FulfillmentPackage pkg = requirePackage(packageId);
        Instant now = Instant.now();
        try {
            pkg.updateDimensions(
                    request.weightKg(), request.lengthCm(), request.widthCm(), request.heightCm(), now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(400, ex.getMessage());
        }
        packages.save(pkg);
        return toPackage(pkg, packageItems.findByPackageIdAndTenantId(pkg.getId(), TenantContext.tenantId()));
    }

    @Transactional
    public FulfillmentDtos.PackageResponse addPackageItem(UUID packageId, FulfillmentDtos.AddPackageItemRequest request) {
        FulfillmentPackage pkg = requirePackage(packageId);
        requireOpenFulfillment(pkg.getFulfillmentId());
        if (pkg.getStatus() != PackageStatus.OPEN) {
            throw new ApiException(409, "Only open packages can receive items");
        }
        FulfillmentItem item = items.findByIdAndTenantId(request.fulfillmentItemId(), TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Fulfillment item not found"));
        if (!item.getFulfillmentId().equals(pkg.getFulfillmentId())) {
            throw new ApiException(400, "Fulfillment item does not belong to this package's fulfillment");
        }
        if (request.quantity() < 1) {
            throw new ApiException(400, "Package item quantity must be at least 1");
        }
        if (packageItems.findByPackageIdAndFulfillmentItemId(packageId, item.getId()).isPresent()) {
            throw new ApiException(409, "That fulfillment item is already on this package");
        }
        Instant now = Instant.now();
        try {
            item.addPackedQuantity(request.quantity(), now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        items.save(item);
        PackageItem packageItem = new PackageItem(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                packageId,
                item.getId(),
                request.quantity(),
                now);
        packageItems.save(packageItem);
        return toPackage(pkg, packageItems.findByPackageIdAndTenantId(packageId, TenantContext.tenantId()));
    }

    @Transactional
    public FulfillmentDtos.PackageResponse markPacked(UUID packageId) {
        FulfillmentPackage pkg = requirePackage(packageId);
        Fulfillment fulfillment = requireOpenFulfillment(pkg.getFulfillmentId());
        List<PackageItem> contents = packageItems.findByPackageIdAndTenantId(packageId, TenantContext.tenantId());
        if (contents.isEmpty()) {
            throw new ApiException(400, "Package must contain at least one item");
        }
        Instant now = Instant.now();
        try {
            pkg.markPacked(now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        packages.save(pkg);
        boolean allPacked = packages
                .findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), TenantContext.tenantId())
                .stream()
                .allMatch(p -> p.getStatus() == PackageStatus.PACKED || p.getStatus() == PackageStatus.DISPATCHED);
        if (allPacked && fulfillment.getStatus() == FulfillmentStatus.PACKING) {
            transition(fulfillment, FulfillmentStatus.PACKED, "Packages packed", now);
        }
        return toPackage(pkg, contents);
    }

    @Transactional
    public FulfillmentDtos.ShipmentResponse dispatch(UUID packageId, FulfillmentDtos.DispatchRequest request) {
        UUID tenantId = TenantContext.tenantId();
        // Lock package with tenant scope first so foreign packages return 404 (never unscoped 409).
        FulfillmentPackage pkg = packages
                .findByIdAndTenantIdForUpdate(packageId, tenantId)
                .orElseThrow(() -> new ApiException(404, "Package not found"));
        if (pkg.getStatus() != PackageStatus.PACKED) {
            throw new ApiException(409, "Only packed packages can be dispatched");
        }
        if (shipments.existsByPackageIdAndTenantId(packageId, tenantId)) {
            throw new ApiException(409, "Package has already been dispatched");
        }
        Fulfillment fulfillment = requireOpenFulfillment(pkg.getFulfillmentId());
        List<PackageItem> contents = packageItems.findByPackageIdAndTenantId(packageId, TenantContext.tenantId());
        if (contents.isEmpty()) {
            throw new ApiException(400, "Package has no items to dispatch");
        }

        Instant now = Instant.now();
        OrderDtos.OrderResponse order = orders.get(fulfillment.getOrderId());
        String orderRef = orders.reservationReference(order.id());

        Map<String, Integer> aggregates = new LinkedHashMap<>();
        Map<String, FulfillmentItem> itemByKey = new HashMap<>();
        for (PackageItem content : contents) {
            FulfillmentItem item = items.findByIdAndTenantId(content.getFulfillmentItemId(), TenantContext.tenantId())
                    .orElseThrow(() -> new ApiException(404, "Fulfillment item not found"));
            String key = item.getSkuId() + "#" + item.getWarehouseId();
            aggregates.merge(key, content.getQuantity(), Integer::sum);
            itemByKey.put(key, item);
            try {
                item.addDispatchedQuantity(content.getQuantity(), now);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(409, ex.getMessage());
            }
            items.save(item);
        }

        // Deterministic inventory lock order: (skuId, warehouseId).
        List<Map.Entry<String, Integer>> lockOrdered = aggregates.entrySet().stream()
                .sorted(java.util.Comparator.comparing(
                        (Map.Entry<String, Integer> e) -> {
                            FulfillmentItem sample = itemByKey.get(e.getKey());
                            return InventoryLockKeys.of(sample.getSkuId(), sample.getWarehouseId());
                        },
                        InventoryLockKeys.ORDER))
                .toList();
        for (Map.Entry<String, Integer> entry : lockOrdered) {
            FulfillmentItem sample = itemByKey.get(entry.getKey());
            inventory.consumeReservation(new InventoryDtos.ConsumeReservationRequest(
                    sample.getSkuId(),
                    sample.getWarehouseId(),
                    entry.getValue(),
                    orderRef,
                    packageId.toString(),
                    "Dispatch " + pkg.getPackageReference()));
        }

        try {
            pkg.markDispatched(now);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(409, ex.getMessage());
        }
        packages.save(pkg);

        Shipment shipment;
        try {
            shipment = shipments.saveAndFlush(new Shipment(
                    UUID.randomUUID(),
                    TenantContext.tenantId(),
                    fulfillment.getId(),
                    packageId,
                    nextNumber(TenantContext.tenantId(), "SHP"),
                    blankToNull(request == null ? null : request.carrierName()),
                    blankToNull(request == null ? null : request.trackingNumber()),
                    now));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(409, "Package has already been dispatched");
        }

        List<FulfillmentItem> fulfillmentItems =
                items.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), TenantContext.tenantId());
        boolean remainingPackable =
                fulfillmentItems.stream().anyMatch(item -> item.remainingPackable() > 0);
        List<FulfillmentPackage> allPackages =
                packages.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), TenantContext.tenantId());
        boolean allPackagesDispatched =
                !allPackages.isEmpty() && allPackages.stream().allMatch(p -> p.getStatus() == PackageStatus.DISPATCHED);
        if (!remainingPackable && allPackagesDispatched) {
            transition(fulfillment, FulfillmentStatus.DISPATCHED, "All picked quantities dispatched", now);
        }

        int ordered = order.items().stream().mapToInt(OrderDtos.OrderItemResponse::quantity).sum();
        int dispatched = items.sumDispatchedForOrder(TenantContext.tenantId(), order.id());
        orders.syncFulfillmentProgress(order.id(), ordered, dispatched);

        return toShipment(shipment);
    }

    @Transactional(readOnly = true)
    public List<FulfillmentDtos.StatusHistoryResponse> history(UUID fulfillmentId) {
        requireFulfillment(fulfillmentId);
        return history
                .findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillmentId, TenantContext.tenantId())
                .stream()
                .map(entry -> new FulfillmentDtos.StatusHistoryResponse(
                        entry.getId(),
                        entry.getPreviousStatus(),
                        entry.getNewStatus(),
                        entry.getReason(),
                        entry.getPerformedByUserId(),
                        entry.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public FulfillmentDtos.ShipmentPageResponse listShipments(String q, String bookingStatus, int page, int size) {
        requirePage(page, size);
        Page<Shipment> result = shipments.search(
                TenantContext.tenantId(),
                normalize(q),
                normalize(bookingStatus),
                PageRequest.of(page, size, PageSorts.desc("createdAt")));
        return new FulfillmentDtos.ShipmentPageResponse(
                result.getContent().stream().map(this::toShipment).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public FulfillmentDtos.ShipmentResponse getShipment(UUID id) {
        Shipment shipment = shipments
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipment not found"));
        return toShipment(shipment);
    }

    @Transactional(readOnly = true)
    public int dispatchedQuantityForOrderItem(UUID orderItemId) {
        return items.sumDispatchedForOrderItem(TenantContext.tenantId(), orderItemId);
    }

    /**
     * Units still requiring pick for an order line.
     *
     * <pre>
     * outstandingPick = max(0, orderedQuantity − Σ PickTask.pickedQuantity on non-CANCELLED fulfillments)
     * </pre>
     *
     * Pick-task quantities are used (not only {@code FulfillmentItem.pickedQuantity}) so in-progress
     * picks are not re-requested on the picklist. Cancelled waves are excluded. After short-pick
     * clamp, residual quantity reappears until a later wave picks it.
     */
    @Transactional(readOnly = true)
    public int outstandingPickQuantityForOrderItem(UUID orderItemId, int orderedQuantity) {
        if (orderedQuantity < 0) {
            throw new ApiException(400, "Ordered quantity cannot be negative");
        }
        int picked = pickTasks.sumPickedForOrderItem(TenantContext.tenantId(), orderItemId);
        return Math.max(0, orderedQuantity - picked);
    }

    /**
     * True when at least one non-cancelled fulfillment for the given orders has finished picking
     * (status {@code PICKED} or later).
     */
    @Transactional(readOnly = true)
    public boolean hasFinishedPickWorkForOrders(java.util.Collection<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return false;
        }
        UUID tenantId = TenantContext.tenantId();
        for (UUID orderId : orderIds) {
            for (Fulfillment fulfillment : fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(tenantId, orderId)) {
                if (fulfillment.getStatus() == FulfillmentStatus.CANCELLED) {
                    continue;
                }
                if (fulfillment.getStatus() == FulfillmentStatus.PICKED
                        || fulfillment.getStatus() == FulfillmentStatus.PACKING
                        || fulfillment.getStatus() == FulfillmentStatus.PACKED
                        || fulfillment.getStatus() == FulfillmentStatus.DISPATCHED) {
                    return true;
                }
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public List<FulfillmentDtos.DispatchedOrderItem> dispatchedLinesForOrder(UUID orderId) {
        orders.get(orderId);
        UUID tenantId = TenantContext.tenantId();
        List<Fulfillment> orderFulfillments = fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(tenantId, orderId);
        Map<UUID, FulfillmentDtos.DispatchedOrderItem> byOrderItem = new LinkedHashMap<>();
        for (Fulfillment fulfillment : orderFulfillments) {
            if (fulfillment.getStatus() == FulfillmentStatus.CANCELLED) {
                continue;
            }
            for (FulfillmentItem item :
                    items.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), tenantId)) {
                if (item.getDispatchedQuantity() <= 0) {
                    continue;
                }
                byOrderItem.merge(
                        item.getOrderItemId(),
                        new FulfillmentDtos.DispatchedOrderItem(
                                item.getOrderItemId(),
                                item.getSkuId(),
                                item.getWarehouseId(),
                                fulfillment.getId(),
                                item.getDispatchedQuantity()),
                        (left, right) -> new FulfillmentDtos.DispatchedOrderItem(
                                left.orderItemId(),
                                left.skuId(),
                                left.warehouseId(),
                                left.fulfillmentId(),
                                left.dispatchedQuantity() + right.dispatchedQuantity()));
            }
        }
        return List.copyOf(byOrderItem.values());
    }

    @Transactional(readOnly = true)
    public List<FulfillmentDtos.ShipmentLine> linesForShipment(UUID shipmentId) {
        Shipment shipment = shipments
                .findByIdAndTenantId(shipmentId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipment not found"));
        UUID tenantId = TenantContext.tenantId();
        List<PackageItem> pkgItems = packageItems.findByPackageIdAndTenantId(shipment.getPackageId(), tenantId);
        List<FulfillmentDtos.ShipmentLine> lines = new ArrayList<>();
        for (PackageItem pkgItem : pkgItems) {
            FulfillmentItem item = items.findByIdAndTenantId(pkgItem.getFulfillmentItemId(), tenantId)
                    .orElseThrow(() -> new ApiException(404, "Fulfillment item not found"));
            lines.add(new FulfillmentDtos.ShipmentLine(
                    item.getOrderItemId(),
                    item.getSkuId(),
                    item.getWarehouseId(),
                    shipment.getFulfillmentId(),
                    item.getId(),
                    pkgItem.getQuantity()));
        }
        return lines;
    }

    private int heldUndispickedForOrderSkuWarehouse(UUID tenantId, UUID orderId, UUID skuId, UUID warehouseId) {
        int held = 0;
        for (Fulfillment existing : fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(tenantId, orderId)) {
            if (existing.getStatus() == FulfillmentStatus.CANCELLED) {
                continue;
            }
            for (FulfillmentItem existingItem :
                    items.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(existing.getId(), tenantId)) {
                if (existingItem.getSkuId().equals(skuId) && existingItem.getWarehouseId().equals(warehouseId)) {
                    held += existingItem.undispickedRequested();
                }
            }
        }
        return held;
    }

    private static String skuWarehouseKey(UUID skuId, UUID warehouseId) {
        return skuId + ":" + warehouseId;
    }

    private Fulfillment requireFulfillment(UUID id) {
        return fulfillments
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Fulfillment not found"));
    }

    private Fulfillment requireOpenFulfillment(UUID id) {
        Fulfillment fulfillment = requireFulfillment(id);
        if (fulfillment.getStatus() == FulfillmentStatus.CANCELLED) {
            throw new ApiException(409, "Fulfillment is cancelled");
        }
        if (fulfillment.getStatus() == FulfillmentStatus.DISPATCHED) {
            throw new ApiException(409, "Fulfillment is already dispatched");
        }
        orders.requireActiveForFulfillmentWork(fulfillment.getOrderId());
        return fulfillment;
    }

    private FulfillmentPackage requirePackage(UUID id) {
        return packages
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Package not found"));
    }

    private void transition(Fulfillment fulfillment, FulfillmentStatus next, String reason, Instant now) {
        FulfillmentStatus previous = fulfillment.getStatus();
        if (previous == next) {
            return;
        }
        fulfillment.transitionTo(next, now);
        fulfillments.save(fulfillment);
        recordHistory(fulfillment, previous, next, reason, now);
    }

    private void recordHistory(
            Fulfillment fulfillment,
            FulfillmentStatus previous,
            FulfillmentStatus next,
            String reason,
            Instant createdAt) {
        history.save(new FulfillmentStatusHistory(
                UUID.randomUUID(),
                fulfillment.getTenantId(),
                fulfillment.getId(),
                previous,
                next,
                reason,
                TenantContext.userId(),
                createdAt));
    }

    private String nextNumber(UUID tenantId, String prefix) {
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = prefix + "-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase()
                    + "-" + Integer.toString((int) (Math.random() * 0xFFF), 36).toUpperCase();
            if (prefix.equals("FF") && !fulfillments.existsByTenantIdAndFulfillmentNumber(tenantId, candidate)) {
                return candidate;
            }
            if (prefix.equals("SHP") && !shipments.existsByTenantIdAndShipmentReference(tenantId, candidate)) {
                return candidate;
            }
            if (prefix.equals("PKG")) {
                return candidate;
            }
        }
        throw new ApiException(500, "Could not allocate a reference number");
    }

    /** Safe for VARCHAR(40); never calls substring past the generated length (F-02). */
    static String truncatePackageReference(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return "PKG";
        }
        return candidate.length() <= 40 ? candidate : candidate.substring(0, 40);
    }

    private FulfillmentDtos.FulfillmentSummaryResponse toSummary(
            Fulfillment fulfillment, List<FulfillmentItem> itemList, String internalOrderNumber) {
        String orderNumber = internalOrderNumber;
        if (orderNumber == null) {
            orderNumber = orders.get(fulfillment.getOrderId()).internalOrderNumber();
        }
        int requested = itemList.stream().mapToInt(FulfillmentItem::getRequestedQuantity).sum();
        int picked = itemList.stream().mapToInt(FulfillmentItem::getPickedQuantity).sum();
        int packed = itemList.stream().mapToInt(FulfillmentItem::getPackedQuantity).sum();
        int dispatched = itemList.stream().mapToInt(FulfillmentItem::getDispatchedQuantity).sum();
        return new FulfillmentDtos.FulfillmentSummaryResponse(
                fulfillment.getId(),
                fulfillment.getOrderId(),
                orderNumber,
                fulfillment.getFulfillmentNumber(),
                fulfillment.getStatus(),
                requested,
                picked,
                packed,
                dispatched,
                fulfillment.getCreatedAt(),
                fulfillment.getUpdatedAt());
    }

    private FulfillmentDtos.FulfillmentResponse toDetail(Fulfillment fulfillment) {
        OrderDtos.OrderResponse order = orders.get(fulfillment.getOrderId());
        List<FulfillmentItem> itemList =
                items.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), fulfillment.getTenantId());
        List<PickTask> tasks =
                pickTasks.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), fulfillment.getTenantId());
        List<FulfillmentPackage> pkgs =
                packages.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), fulfillment.getTenantId());
        List<Shipment> shipmentList =
                shipments.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), fulfillment.getTenantId());
        return new FulfillmentDtos.FulfillmentResponse(
                fulfillment.getId(),
                fulfillment.getTenantId(),
                fulfillment.getOrderId(),
                order.internalOrderNumber(),
                fulfillment.getFulfillmentNumber(),
                fulfillment.getStatus(),
                itemList.stream()
                        .map(item -> new FulfillmentDtos.FulfillmentItemResponse(
                                item.getId(),
                                item.getOrderItemId(),
                                item.getSkuId(),
                                item.getWarehouseId(),
                                item.getRequestedQuantity(),
                                item.getPickedQuantity(),
                                item.getPackedQuantity(),
                                item.getDispatchedQuantity()))
                        .toList(),
                tasks.stream().map(this::toPickTask).toList(),
                pkgs.stream()
                        .map(pkg -> toPackage(
                                pkg, packageItems.findByPackageIdAndTenantId(pkg.getId(), fulfillment.getTenantId())))
                        .toList(),
                shipmentList.stream().map(this::toShipment).toList(),
                fulfillment.getCreatedAt(),
                fulfillment.getUpdatedAt());
    }

    private FulfillmentDtos.PickTaskResponse toPickTask(PickTask task) {
        return new FulfillmentDtos.PickTaskResponse(
                task.getId(),
                task.getFulfillmentId(),
                task.getFulfillmentItemId(),
                task.getWarehouseId(),
                task.getSkuId(),
                task.getRequestedQuantity(),
                task.getPickedQuantity(),
                task.getStatus(),
                task.getAssignedUserId(),
                task.getCompletedAt());
    }

    private FulfillmentDtos.PackageResponse toPackage(FulfillmentPackage pkg, List<PackageItem> contents) {
        return new FulfillmentDtos.PackageResponse(
                pkg.getId(),
                pkg.getFulfillmentId(),
                pkg.getPackageReference(),
                pkg.getWeightKg(),
                pkg.getLengthCm(),
                pkg.getWidthCm(),
                pkg.getHeightCm(),
                pkg.getStatus(),
                contents.stream()
                        .map(item -> new FulfillmentDtos.PackageItemResponse(
                                item.getId(), item.getFulfillmentItemId(), item.getQuantity()))
                        .toList(),
                pkg.getCreatedAt(),
                pkg.getUpdatedAt());
    }

    private FulfillmentDtos.ShipmentResponse toShipment(Shipment shipment) {
        return new FulfillmentDtos.ShipmentResponse(
                shipment.getId(),
                shipment.getFulfillmentId(),
                shipment.getPackageId(),
                shipment.getShipmentReference(),
                shipment.getCarrierName(),
                shipment.getTrackingNumber(),
                shipment.getStatus(),
                shipment.getBookingStatus(),
                shipment.getCourierConfigId(),
                shipment.getProviderCode(),
                shipment.getProviderBookingReference(),
                shipment.getBookedAt(),
                shipment.getBookingError(),
                shipment.getDispatchedAt(),
                shipment.getCreatedAt(),
                shipment.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public Shipment requireShipment(UUID shipmentId) {
        return shipments
                .findByIdAndTenantId(shipmentId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipment not found"));
    }

    @Transactional
    public Shipment saveShipment(Shipment shipment) {
        return shipments.save(shipment);
    }

    @Transactional(readOnly = true)
    public long countByStatuses(java.util.Collection<FulfillmentStatus> statuses) {
        return fulfillments.countByTenantIdAndStatusIn(TenantContext.tenantId(), statuses);
    }

    @Transactional(readOnly = true)
    public long countShipmentsByBookingStatuses(java.util.Collection<String> bookingStatuses) {
        return shipments.countByTenantIdAndBookingStatusIn(TenantContext.tenantId(), bookingStatuses);
    }

    @Transactional(readOnly = true)
    public boolean hasNonCancelledForOrder(UUID orderId) {
        return fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(TenantContext.tenantId(), orderId).stream()
                .anyMatch(f -> f.getStatus() != FulfillmentStatus.CANCELLED);
    }

    @Transactional(readOnly = true)
    public String latestFulfillmentStatus(UUID orderId) {
        List<Fulfillment> orderFulfillments =
                fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(TenantContext.tenantId(), orderId);
        return orderFulfillments.isEmpty()
                ? null
                : orderFulfillments.get(orderFulfillments.size() - 1).getStatus().name();
    }

    /** Latest fulfillment status per order for list enrichment (one query). */
    @Transactional(readOnly = true)
    public Map<UUID, String> latestFulfillmentStatuses(java.util.Collection<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> latest = new HashMap<>();
        for (Fulfillment fulfillment : fulfillments.findByTenantIdAndOrderIdInOrderByOrderIdAscCreatedAtAsc(
                TenantContext.tenantId(), orderIds)) {
            latest.put(fulfillment.getOrderId(), fulfillment.getStatus().name());
        }
        return latest;
    }

    private void requirePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
    }

    private String normalize(String value) {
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
