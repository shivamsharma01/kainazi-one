package com.kainazi.one.order;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelConnectionStatus;
import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.inventory.InventoryDtos;
import com.kainazi.one.inventory.InventoryLockKeys;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.product.ProductDtos;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    public static final int MAX_BULK_SIZE = 50;

    private final SalesOrderRepository orders;
    private final OrderItemRepository items;
    private final OrderStatusHistoryRepository history;
    private final ChannelConnectionService channels;
    private final ProductService products;
    private final WarehouseService warehouses;
    private final InventoryService inventory;
    private final OrderOpsHooks opsHooks;
    private final OrderFulfillmentHooks fulfillmentHooks;
    private final OrderService self;

    public OrderService(
            SalesOrderRepository orders,
            OrderItemRepository items,
            OrderStatusHistoryRepository history,
            ChannelConnectionService channels,
            ProductService products,
            WarehouseService warehouses,
            InventoryService inventory,
            @org.springframework.beans.factory.annotation.Autowired(required = false) OrderOpsHooks opsHooks,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
                    OrderFulfillmentHooks fulfillmentHooks,
            @Lazy OrderService self) {
        this.orders = orders;
        this.items = items;
        this.history = history;
        this.channels = channels;
        this.products = products;
        this.warehouses = warehouses;
        this.inventory = inventory;
        this.opsHooks = opsHooks == null ? OrderOpsHooks.NOOP : opsHooks;
        this.fulfillmentHooks = fulfillmentHooks == null ? OrderFulfillmentHooks.NOOP : fulfillmentHooks;
        this.self = self;
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderPageResponse list(
            String q,
            OrderStatus status,
            UUID channelConnectionId,
            OrderSource source,
            Instant fromDate,
            Instant toDate,
            int page,
            int size,
            String sort) {
        return list(q, null, null, null, null, status, channelConnectionId, null, source, fromDate, toDate, null, null, page, size, sort);
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderPageResponse list(
            String q,
            String internalOrderId,
            String externalOrderId,
            String sku,
            UUID warehouseId,
            OrderStatus status,
            UUID channelConnectionId,
            com.kainazi.one.channel.ChannelType channelType,
            OrderSource source,
            Instant fromDate,
            Instant toDate,
            Instant slaBefore,
            Instant slaAfter,
            int page,
            int size,
            String sort) {
        requirePage(page, size);
        if (channelConnectionId != null) {
            channels.requireOwnedConnection(channelConnectionId);
        }
        java.util.Collection<UUID> channelIds = java.util.List.of();
        boolean channelIdsEmpty = true;
        if (channelType != null) {
            channelIds = channels.findIdsByType(channelType);
            channelIdsEmpty = false;
            if (channelIds.isEmpty()) {
                return new OrderDtos.OrderPageResponse(java.util.List.of(), page, size, 0, 0);
            }
        }
        PageRequest pageable = PageRequest.of(page, size, parseSort(sort));
        Page<SalesOrder> result = orders.search(
                TenantContext.tenantId(),
                normalizeQuery(q),
                normalizeQuery(internalOrderId),
                normalizeQuery(externalOrderId),
                status,
                channelConnectionId,
                channelIds,
                channelIdsEmpty,
                source,
                fromDate,
                toDate,
                slaBefore,
                slaAfter,
                warehouseId,
                normalizeQuery(sku),
                pageable);
        Map<UUID, ChannelDtos.ChannelResponse> channelCache = new HashMap<>();
        List<UUID> ids = result.getContent().stream().map(SalesOrder::getId).toList();
        Map<UUID, OrderOpsHooks.OrderListExtras> extras = opsHooks.enrichSummaries(ids);
        List<OrderDtos.OrderSummaryResponse> summaries = result.getContent().stream()
                .map(order -> toSummary(order, channelCache, extras.get(order.getId())))
                .toList();
        return new OrderDtos.OrderPageResponse(
                summaries, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderResponse get(UUID id) {
        SalesOrder order = requireOrder(id);
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse create(OrderDtos.CreateOrderRequest request) {
        return createInternal(request, OrderSource.MANUAL);
    }

    /**
     * Marketplace ingestion entry point. Creates an internal order with source CHANNEL.
     * Does not confirm or reserve stock. Requires a non-blank external order id.
     */
    @Transactional
    public OrderDtos.OrderResponse createChannelImport(OrderDtos.CreateOrderRequest request) {
        if (blankToNull(request.externalOrderId()) == null) {
            throw new ApiException(400, "External order id is required for marketplace imports");
        }
        return createInternal(request, OrderSource.CHANNEL);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<OrderDtos.OrderResponse> findByExternalOrderId(
            UUID channelConnectionId, String externalOrderId) {
        if (externalOrderId == null || externalOrderId.isBlank()) {
            return java.util.Optional.empty();
        }
        return orders.findByTenantIdAndChannelConnectionIdAndExternalOrderId(
                        TenantContext.tenantId(), channelConnectionId, externalOrderId.trim())
                .map(this::toDetail);
    }

    private OrderDtos.OrderResponse createInternal(OrderDtos.CreateOrderRequest request, OrderSource source) {
        ChannelDtos.ChannelResponse channel = channels.get(request.channelConnectionId());
        // F-51: manual (and channel-import) order creation requires an ACTIVE connection.
        // Marketplace sync already gates via requireActiveOwnedEntity; this closes the manual path.
        if (channel.status() != ChannelConnectionStatus.ACTIVE) {
            throw new ApiException(409, "Channel connection must be ACTIVE to create orders");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException(400, "At least one order item is required");
        }

        UUID tenantId = TenantContext.tenantId();
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();
        Instant orderDate = request.orderDate() == null ? now : request.orderDate();
        String currency = request.currency() == null || request.currency().isBlank()
                ? "INR"
                : request.currency().trim().toUpperCase();
        if (currency.length() != 3) {
            throw new ApiException(400, "Currency must be a 3-letter code");
        }

        OrderDtos.AddressDto shipping = request.shippingAddress();
        OrderDtos.OptionalAddressDto billing = request.billingAddress();
        validateOptionalBilling(billing);

        BigDecimal discountAmount = OrderMoney.moneyOrZero(request.discountAmount(), "Discount amount");
        BigDecimal taxAmount = OrderMoney.moneyOrZero(request.taxAmount(), "Tax amount");
        BigDecimal shippingAmount = OrderMoney.moneyOrZero(request.shippingAmount(), "Shipping amount");

        List<OrderItem> createdItems = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        BigDecimal itemsTotal = BigDecimal.ZERO.setScale(2);
        for (OrderDtos.CreateOrderItemRequest line : request.items()) {
            if (line.quantity() < 1) {
                throw new ApiException(400, "Item quantity must be at least 1");
            }
            ProductDtos.SkuResponse sku = products.requireActiveSku(line.skuId());
            warehouses.requireActiveWarehouse(line.warehouseId());
            ProductDtos.ProductResponse product = products.getProduct(sku.productId());
            BigDecimal unitPrice = OrderMoney.money(line.unitPrice(), "Unit price");
            BigDecimal discount = OrderMoney.moneyOrZero(line.discount(), "Item discount");
            BigDecimal tax = OrderMoney.moneyOrZero(line.tax(), "Item tax");
            BigDecimal lineTotal = OrderMoney.lineTotal(unitPrice, line.quantity(), discount, tax);
            // Subtotal remains qty×unit (gross). Order total uses Σ line totals so line discount/tax apply (F-06).
            subtotal = subtotal.add(OrderMoney.lineGross(unitPrice, line.quantity()));
            itemsTotal = itemsTotal.add(lineTotal);
            createdItems.add(new OrderItem(
                    UUID.randomUUID(),
                    tenantId,
                    orderId,
                    sku.id(),
                    line.warehouseId(),
                    sku.sellerSkuCode(),
                    product.name(),
                    blankToNull(line.externalLineId()),
                    line.quantity(),
                    unitPrice,
                    discount,
                    tax,
                    lineTotal,
                    now));
        }

        BigDecimal total = OrderMoney.orderTotal(itemsTotal, discountAmount, taxAmount, shippingAmount);
        String internalNumber = nextInternalNumber(tenantId);
        String externalId = blankToNull(request.externalOrderId());
        if (source == OrderSource.CHANNEL && externalId != null) {
            if (orders.findByTenantIdAndChannelConnectionIdAndExternalOrderId(tenantId, channel.id(), externalId)
                    .isPresent()) {
                throw new ApiException(409, "An order with that external id already exists for this channel");
            }
        }

        SalesOrder order = new SalesOrder(
                orderId,
                tenantId,
                channel.id(),
                externalId,
                internalNumber,
                source,
                OrderStatus.NEW,
                orderDate,
                requireText(request.customerName(), "Customer name is required"),
                blankToNull(request.customerEmail()),
                blankToNull(request.customerPhone()),
                requireText(shipping.line1(), "Shipping address line 1 is required"),
                blankToNull(shipping.line2()),
                requireText(shipping.city(), "Shipping city is required"),
                requireText(shipping.state(), "Shipping state is required"),
                requireText(shipping.postalCode(), "Shipping postal code is required"),
                requireText(shipping.country(), "Shipping country is required"),
                billing == null ? null : blankToNull(billing.line1()),
                billing == null ? null : blankToNull(billing.line2()),
                billing == null ? null : blankToNull(billing.city()),
                billing == null ? null : blankToNull(billing.state()),
                billing == null ? null : blankToNull(billing.postalCode()),
                billing == null ? null : blankToNull(billing.country()),
                currency,
                subtotal,
                discountAmount,
                taxAmount,
                shippingAmount,
                total,
                blankToNull(request.notes()),
                now,
                now);

        try {
            orders.saveAndFlush(order);
            items.saveAll(createdItems);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new ApiException(409, "An order with that external id already exists for this channel");
        }
        String reason = source == OrderSource.CHANNEL ? "Marketplace order imported" : "Order created";
        recordHistory(order, null, OrderStatus.NEW, reason, now);
        opsHooks.recordActivity(
                order.getId(),
                source == OrderSource.CHANNEL ? "ORDER_IMPORTED" : "ORDER_CREATED",
                Map.of("internalOrderNumber", order.getInternalOrderNumber()));
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse confirm(UUID id, OrderDtos.TransitionRequest request) {
        // Lock order row before inventory locks: (order) → sorted (skuId, warehouseId).
        SalesOrder order = requireOrderForUpdate(id);
        OrderStatus previous = order.getStatus();
        OrderStatusTransitions.requireAllowed(previous, OrderStatus.CONFIRMED);
        Instant now = Instant.now();

        String reference = reservationReference(order.getId());
        if (!inventory.listActiveReservationsForReference(reference).isEmpty()) {
            throw new ApiException(409, "Stock is already reserved for this order");
        }
        List<AggregateLine> aggregates = aggregateItemsSorted(order.getId(), order.getTenantId());
        for (AggregateLine line : aggregates) {
            inventory.reserve(new InventoryDtos.ReserveRequest(
                    line.skuId(),
                    line.warehouseId(),
                    line.quantity(),
                    reference,
                    "Order confirmation " + order.getInternalOrderNumber()));
        }

        order.transitionTo(OrderStatus.CONFIRMED, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.CONFIRMED, blankToNull(request == null ? null : request.reason()), now);
        opsHooks.recordActivity(order.getId(), "STATUS_CHANGED", Map.of("to", "CONFIRMED"));
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse hold(UUID id, OrderDtos.TransitionRequest request) {
        SalesOrder order = requireOrderForUpdate(id);
        OrderStatus previous = order.getStatus();
        Instant now = Instant.now();
        order.transitionTo(OrderStatus.ON_HOLD, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.ON_HOLD, blankToNull(request == null ? null : request.reason()), now);
        opsHooks.recordActivity(order.getId(), "HOLD_APPLIED", Map.of());
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse releaseHold(UUID id, OrderDtos.TransitionRequest request) {
        SalesOrder order = requireOrderForUpdate(id);
        OrderStatus previous = order.getStatus();
        Instant now = Instant.now();
        order.transitionTo(OrderStatus.NEW, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.NEW, blankToNull(request == null ? null : request.reason()), now);
        opsHooks.recordActivity(order.getId(), "HOLD_RELEASED", Map.of());
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse cancel(UUID id, OrderDtos.CancelRequest request) {
        SalesOrder order = requireOrderForUpdate(id);
        OrderStatus previous = order.getStatus();
        OrderStatusTransitions.requireAllowed(previous, OrderStatus.CANCELLED);
        Instant now = Instant.now();
        String reason = requireText(request.reason(), "Cancellation reason is required");
        // Cancel open picking/packing work before releasing reservations.
        // Partially dispatched orders may still cancel the remainder when every
        // fulfillment with dispatched qty is already terminal (DISPATCHED).
        fulfillmentHooks.cancelOpenForOrder(order.getId(), "Order cancelled: " + reason);
        if (OrderStatusTransitions.releasesReservationsOnCancel(previous)) {
            // Only ACTIVE reservations are released; already consumed dispatch quantities stay deducted.
            inventory.releaseAllForReference(reservationReference(order.getId()), "Order cancelled: " + reason);
        }
        order.transitionTo(OrderStatus.CANCELLED, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.CANCELLED, reason, now);
        opsHooks.recordActivity(order.getId(), "CANCELLATION", Map.of("reason", reason == null ? "" : reason));
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse requireFulfillableOrder(UUID id) {
        SalesOrder order = requireOrderForUpdate(id);
        if (!OrderStatusTransitions.canCreateFulfillment(order.getStatus())) {
            throw new ApiException(409, "Order is not eligible for fulfillment");
        }
        return toDetail(order);
    }

    /** Locks the order and rejects cancelled orders for pick/pack/dispatch. */
    @Transactional
    public void requireActiveForFulfillmentWork(UUID id) {
        SalesOrder order = requireOrderForUpdate(id);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new ApiException(409, "Cannot continue fulfillment for a cancelled order");
        }
        if (order.getStatus() == OrderStatus.FULFILLED) {
            throw new ApiException(409, "Order is already fulfilled");
        }
    }

    @Transactional
    public OrderDtos.OrderResponse markProcessing(UUID orderId, String reason) {
        SalesOrder order = requireOrderForUpdate(orderId);
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw new ApiException(409, "Only CONFIRMED orders can move to processing");
        }
        Instant now = Instant.now();
        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.PROCESSING, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.PROCESSING, blankToNull(reason), now);
        opsHooks.recordActivity(order.getId(), "STATUS_CHANGED", Map.of("to", "PROCESSING"));
        return toDetail(order);
    }

    @Transactional
    public void syncFulfillmentProgress(UUID orderId, int orderedQuantity, int dispatchedQuantity) {
        if (orderedQuantity < 1) {
            throw new ApiException(400, "Ordered quantity must be at least 1");
        }
        if (dispatchedQuantity < 0 || dispatchedQuantity > orderedQuantity) {
            throw new ApiException(400, "Dispatched quantity is invalid for the order");
        }
        SalesOrder order = requireOrderForUpdate(orderId);
        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.FULFILLED) {
            return;
        }
        OrderStatus target;
        if (dispatchedQuantity == 0) {
            target = order.getStatus() == OrderStatus.CONFIRMED ? OrderStatus.PROCESSING : order.getStatus();
            if (target == order.getStatus()) {
                return;
            }
        } else if (dispatchedQuantity < orderedQuantity) {
            target = OrderStatus.PARTIALLY_FULFILLED;
        } else {
            target = OrderStatus.FULFILLED;
        }
        if (target == order.getStatus()) {
            return;
        }
        Instant now = Instant.now();
        OrderStatus previous = order.getStatus();
        if (previous == OrderStatus.CONFIRMED && target != OrderStatus.PROCESSING) {
            order.transitionTo(OrderStatus.PROCESSING, now);
            previous = OrderStatus.PROCESSING;
            orders.save(order);
            recordHistory(order, OrderStatus.CONFIRMED, OrderStatus.PROCESSING, "Fulfillment in progress", now);
        }
        order.transitionTo(target, now);
        orders.save(order);
        recordHistory(order, previous, target, "Fulfillment progress updated", now);
    }

    public String reservationReference(UUID orderId) {
        return orderId.toString();
    }

    @Transactional(readOnly = true)
    public List<OrderDtos.StatusHistoryResponse> history(UUID id) {
        requireOrder(id);
        return history.findByOrderIdAndTenantIdOrderByCreatedAtAsc(id, TenantContext.tenantId()).stream()
                .map(entry -> new OrderDtos.StatusHistoryResponse(
                        entry.getId(),
                        entry.getPreviousStatus(),
                        entry.getNewStatus(),
                        entry.getReason(),
                        entry.getPerformedByUserId(),
                        entry.getCreatedAt()))
                .toList();
    }

    public OrderDtos.BulkActionResponse bulkAction(OrderDtos.BulkActionRequest request) {
        if (request.orderIds() == null || request.orderIds().isEmpty()) {
            throw new ApiException(400, "At least one order id is required");
        }
        if (request.orderIds().size() > MAX_BULK_SIZE) {
            throw new ApiException(400, "Bulk action supports at most " + MAX_BULK_SIZE + " orders");
        }
        if (request.action() == null) {
            throw new ApiException(400, "Bulk action is required");
        }
        if (request.action() == OrderBulkAction.CANCEL
                && (request.reason() == null || request.reason().trim().isEmpty())) {
            throw new ApiException(400, "Cancellation reason is required");
        }
        if (request.action() == OrderBulkAction.ASSIGN_WAREHOUSE && request.warehouseId() == null) {
            throw new ApiException(400, "warehouseId is required for ASSIGN_WAREHOUSE");
        }
        if (request.action() == OrderBulkAction.ADD_TO_BATCH && request.batchId() == null) {
            throw new ApiException(400, "batchId is required for ADD_TO_BATCH");
        }

        Set<UUID> uniqueIds = new LinkedHashSet<>(request.orderIds());
        List<OrderDtos.BulkActionItemResult> results = new ArrayList<>();
        StringBuilder export = request.action() == OrderBulkAction.EXPORT ? new StringBuilder("orderId,internalOrderNumber,status,externalOrderId\n") : null;
        for (UUID orderId : uniqueIds) {
            try {
                OrderDtos.OrderResponse updated = null;
                String exportLine = null;
                switch (request.action()) {
                    case CONFIRM -> updated = self.confirm(orderId, new OrderDtos.TransitionRequest(request.reason()));
                    case HOLD -> updated = self.hold(orderId, new OrderDtos.TransitionRequest(request.reason()));
                    case RELEASE_HOLD -> updated = self.releaseHold(orderId, new OrderDtos.TransitionRequest(request.reason()));
                    case MOVE_TO_PROCESSING -> updated = self.markProcessing(orderId, request.reason());
                    case CANCEL -> updated = self.cancel(orderId, new OrderDtos.CancelRequest(request.reason().trim()));
                    case ASSIGN_WAREHOUSE -> {
                        self.assignWarehouse(orderId, request.warehouseId());
                        updated = self.get(orderId);
                        opsHooks.recordActivity(orderId, "WAREHOUSE_ASSIGNED", Map.of("warehouseId", request.warehouseId().toString()));
                    }
                    case ADD_TO_BATCH -> {
                        opsHooks.addToBatch(orderId, request.batchId());
                        updated = self.get(orderId);
                        opsHooks.recordActivity(orderId, "ORDER_ADDED_TO_BATCH", Map.of("batchId", request.batchId().toString()));
                    }
                    case EXPORT -> {
                        updated = self.get(orderId);
                        exportLine = CsvExport.escape(updated.id().toString())
                                + ","
                                + CsvExport.escape(updated.internalOrderNumber())
                                + ","
                                + CsvExport.escape(updated.status() == null ? "" : updated.status().name())
                                + ","
                                + CsvExport.escape(updated.externalOrderId());
                        if (export != null) {
                            export.append(exportLine).append('\n');
                        }
                    }
                }
                results.add(new OrderDtos.BulkActionItemResult(
                        orderId, true, true, "OK", updated == null ? null : updated.status(), exportLine));
            } catch (ApiException ex) {
                OrderStatus status = null;
                try {
                    status = self.get(orderId).status();
                } catch (ApiException ignored) {
                }
                results.add(new OrderDtos.BulkActionItemResult(orderId, false, false, ex.getMessage(), status, null));
            } catch (RuntimeException ex) {
                results.add(new OrderDtos.BulkActionItemResult(orderId, false, false, "Unexpected error", null, null));
            }
        }
        return new OrderDtos.BulkActionResponse(results, export == null ? null : export.toString());
    }

    @Transactional(readOnly = true)
    public OrderDtos.BulkPreviewResponse previewBulk(OrderDtos.BulkPreviewRequest request) {
        if (request.orderIds() == null || request.orderIds().isEmpty()) {
            throw new ApiException(400, "At least one order id is required");
        }
        if (request.orderIds().size() > MAX_BULK_SIZE) {
            throw new ApiException(400, "Bulk preview supports at most " + MAX_BULK_SIZE + " orders");
        }
        List<OrderDtos.BulkPreviewItem> items = new ArrayList<>();
        int eligible = 0;
        for (UUID orderId : new LinkedHashSet<>(request.orderIds())) {
            try {
                SalesOrder order = requireOrder(orderId);
                String reason = eligibilityReason(order, request.action(), request.warehouseId(), request.batchId());
                boolean ok = reason == null;
                if (ok) {
                    eligible++;
                }
                items.add(new OrderDtos.BulkPreviewItem(orderId, ok, ok ? "Eligible" : reason, order.getStatus()));
            } catch (ApiException ex) {
                items.add(new OrderDtos.BulkPreviewItem(orderId, false, ex.getMessage(), null));
            }
        }
        return new OrderDtos.BulkPreviewResponse(items, eligible, items.size() - eligible);
    }

    private String eligibilityReason(SalesOrder order, OrderBulkAction action, UUID warehouseId, UUID batchId) {
        return switch (action) {
            case CONFIRM -> OrderStatusTransitions.canConfirm(order.getStatus()) ? null : "Status " + order.getStatus() + " cannot be confirmed";
            case HOLD -> order.getStatus() == OrderStatus.NEW ? null : "Only NEW orders can be held";
            case RELEASE_HOLD -> order.getStatus() == OrderStatus.ON_HOLD ? null : "Only ON_HOLD orders can be released";
            case MOVE_TO_PROCESSING -> order.getStatus() == OrderStatus.CONFIRMED ? null : "Only CONFIRMED orders can move to processing";
            case CANCEL -> OrderStatusTransitions.canCancel(order.getStatus()) ? null : "Status " + order.getStatus() + " cannot be cancelled";
            case ASSIGN_WAREHOUSE -> {
                if (warehouseId == null) yield "warehouseId is required";
                if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.ON_HOLD) {
                    yield "Warehouse can only be assigned for NEW or ON_HOLD orders";
                }
                yield opsHooks.previewAssignWarehouse(order.getId(), warehouseId).orElse(null);
            }
            case ADD_TO_BATCH -> {
                if (batchId == null) yield "batchId is required";
                if (order.getStatus() == OrderStatus.CANCELLED) yield "Cancelled orders cannot join a batch";
                yield opsHooks.previewAddToBatch(order.getId(), batchId).orElse(null);
            }
            case EXPORT -> null;
        };
    }

    private List<AggregateLine> aggregateItemsSorted(UUID orderId, UUID tenantId) {
        Map<String, AggregateLine> aggregates = new LinkedHashMap<>();
        for (OrderItem item : items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId)) {
            String key = item.getSkuId() + "#" + item.getWarehouseId();
            aggregates.merge(
                    key,
                    new AggregateLine(item.getSkuId(), item.getWarehouseId(), item.getQuantity()),
                    (left, right) -> new AggregateLine(
                            left.skuId(), left.warehouseId(), left.quantity() + right.quantity()));
        }
        // Deterministic inventory lock order: (skuId, warehouseId).
        return aggregates.values().stream()
                .sorted(java.util.Comparator.comparing(
                        (AggregateLine line) -> InventoryLockKeys.of(line.skuId(), line.warehouseId()),
                        InventoryLockKeys.ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean exists(UUID id) {
        return orders.existsByIdAndTenantId(id, TenantContext.tenantId());
    }

    @Transactional(readOnly = true)
    public long countByStatus(OrderStatus status) {
        return orders.countByTenantIdAndStatus(TenantContext.tenantId(), status);
    }

    @Transactional(readOnly = true)
    public long countByStatuses(java.util.Collection<OrderStatus> statuses) {
        return orders.countByTenantIdAndStatusIn(TenantContext.tenantId(), statuses);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<OrderDtos.OrderResponse> find(UUID id) {
        return orders.findByIdAndTenantId(id, TenantContext.tenantId()).map(this::toDetail);
    }

    @Transactional(readOnly = true)
    public List<OrderItem> itemsForOrder(UUID orderId) {
        requireOrder(orderId);
        return items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, TenantContext.tenantId());
    }

    @Transactional(readOnly = true)
    public List<OrderItem> itemsForOrderOrEmpty(UUID orderId) {
        if (orders.findByIdAndTenantId(orderId, TenantContext.tenantId()).isEmpty()) {
            return List.of();
        }
        return items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, TenantContext.tenantId());
    }

    /**
     * Batch first-line warehouse ids for order list enrichment (one query). Missing orders are omitted.
     */
    @Transactional(readOnly = true)
    public Map<UUID, UUID> firstWarehouseIdsForOrders(Collection<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, UUID> firstWarehouse = new LinkedHashMap<>();
        for (OrderItem line :
                items.findByTenantIdAndOrderIdInOrderByOrderIdAscCreatedAtAsc(TenantContext.tenantId(), orderIds)) {
            firstWarehouse.putIfAbsent(line.getOrderId(), line.getWarehouseId());
        }
        return firstWarehouse;
    }

    /** Batch internal order numbers for fulfillment list enrichment (one query). */
    @Transactional(readOnly = true)
    public Map<UUID, String> internalNumbersForOrders(Collection<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> numbers = new HashMap<>();
        for (SalesOrder order : orders.findByTenantIdAndIdIn(TenantContext.tenantId(), orderIds)) {
            numbers.put(order.getId(), order.getInternalOrderNumber());
        }
        return numbers;
    }

    @Transactional(readOnly = true)
    public void assertWarehouseAssignable(UUID orderId, UUID warehouseId) {
        SalesOrder order = requireOrder(orderId);
        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.ON_HOLD) {
            throw new ApiException(409, "Warehouse can only be assigned for NEW or ON_HOLD orders");
        }
        if (!inventory.listActiveReservationsForReference(orderId.toString()).isEmpty()) {
            throw new ApiException(409, "Cannot reassign warehouse while stock is reserved for this order");
        }
        if (fulfillmentHooks.hasNonCancelledFulfillment(orderId)) {
            throw new ApiException(409, "Cannot reassign warehouse while fulfillment work exists for this order");
        }
        warehouses.requireActiveWarehouse(warehouseId);
    }

    @Transactional
    public void assignWarehouse(UUID orderId, UUID warehouseId) {
        assertWarehouseAssignable(orderId, warehouseId);
        SalesOrder order = requireOrderForUpdate(orderId);
        List<OrderItem> lines = items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, TenantContext.tenantId());
        for (OrderItem line : lines) {
            line.assignWarehouse(warehouseId);
        }
        items.saveAll(lines);
        order.assignSlaDeadline(order.getSlaDeadline(), Instant.now());
        orders.save(order);
    }

    private SalesOrder requireOrder(UUID id) {
        return orders.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Order not found"));
    }

    private SalesOrder requireOrderForUpdate(UUID id) {
        return orders.findByIdAndTenantIdForUpdate(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Order not found"));
    }

    private void recordHistory(
            SalesOrder order, OrderStatus previous, OrderStatus next, String reason, Instant createdAt) {
        history.save(new OrderStatusHistory(
                UUID.randomUUID(),
                order.getTenantId(),
                order.getId(),
                previous,
                next,
                reason,
                TenantContext.userId(),
                createdAt));
    }

    private String nextInternalNumber(UUID tenantId) {
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "ORD-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase()
                    + "-" + Integer.toString((int) (Math.random() * 0xFFFF), 36).toUpperCase();
            if (!orders.existsByTenantIdAndInternalOrderNumber(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new ApiException(500, "Could not allocate an order number");
    }

    private OrderDtos.OrderSummaryResponse toSummary(
            SalesOrder order,
            Map<UUID, ChannelDtos.ChannelResponse> channelCache,
            OrderOpsHooks.OrderListExtras extras) {
        ChannelDtos.ChannelResponse channel =
                channelCache.computeIfAbsent(order.getChannelConnectionId(), channels::get);
        List<OrderItem> orderItems =
                items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(order.getId(), order.getTenantId());
        int itemCount = orderItems.size();
        UUID warehouseId = extras != null && extras.warehouseId() != null
                ? extras.warehouseId()
                : (orderItems.isEmpty() ? null : orderItems.get(0).getWarehouseId());
        String warehouseName = extras == null ? null : extras.warehouseName();
        if (warehouseName == null && warehouseId != null) {
            warehouseName = warehouses.findName(warehouseId).orElse(null);
        }
        return new OrderDtos.OrderSummaryResponse(
                order.getId(),
                order.getChannelConnectionId(),
                channel.displayName(),
                channel.channelType() == null ? null : channel.channelType().name(),
                order.getExternalOrderId(),
                order.getInternalOrderNumber(),
                order.getOrderSource(),
                order.getStatus(),
                order.getOrderDate(),
                order.getCustomerName(),
                order.getCurrency(),
                order.getTotalAmount(),
                itemCount,
                warehouseId,
                warehouseName,
                extras == null ? null : extras.fulfillmentStatus(),
                order.getSlaDeadline(),
                slaState(order.getSlaDeadline()),
                extras != null && extras.exceptionOpen(),
                extras == null ? null : extras.batchId(),
                extras == null ? null : extras.batchNumber(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }

    static String slaState(Instant deadline) {
        if (deadline == null) {
            return "NONE";
        }
        Instant now = Instant.now();
        if (deadline.isBefore(now)) {
            return "OVERDUE";
        }
        if (deadline.isBefore(now.plusSeconds(4 * 3600))) {
            return "DUE_SOON";
        }
        return "OK";
    }

    private OrderDtos.OrderResponse toDetail(SalesOrder order) {
        ChannelDtos.ChannelResponse channel = channels.get(order.getChannelConnectionId());
        List<OrderItem> orderItems =
                items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(order.getId(), order.getTenantId());
        List<OrderDtos.OrderItemResponse> itemResponses = orderItems.stream()
                .map(item -> new OrderDtos.OrderItemResponse(
                        item.getId(),
                        item.getSkuId(),
                        item.getWarehouseId(),
                        item.getSellerSkuCode(),
                        item.getProductName(),
                        item.getExternalLineId(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getDiscount(),
                        item.getTax(),
                        item.getLineTotal(),
                        item.getCreatedAt()))
                .toList();
        List<OrderDtos.ReservationSummary> reservations = inventory
                .listActiveReservationsForReference(reservationReference(order.getId()))
                .stream()
                .map(r -> new OrderDtos.ReservationSummary(
                        r.skuId(), r.warehouseId(), r.quantity(), r.status().name()))
                .toList();
        return new OrderDtos.OrderResponse(
                order.getId(),
                order.getTenantId(),
                order.getChannelConnectionId(),
                channel.displayName(),
                order.getExternalOrderId(),
                order.getInternalOrderNumber(),
                order.getOrderSource(),
                order.getStatus(),
                order.getOrderDate(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                new OrderDtos.AddressResponse(
                        order.getShippingLine1(),
                        order.getShippingLine2(),
                        order.getShippingCity(),
                        order.getShippingState(),
                        order.getShippingPostalCode(),
                        order.getShippingCountry()),
                order.getBillingLine1() == null
                        ? null
                        : new OrderDtos.AddressResponse(
                                order.getBillingLine1(),
                                order.getBillingLine2(),
                                order.getBillingCity(),
                                order.getBillingState(),
                                order.getBillingPostalCode(),
                                order.getBillingCountry()),
                order.getCurrency(),
                order.getSubtotal(),
                order.getDiscountAmount(),
                order.getTaxAmount(),
                order.getShippingAmount(),
                order.getTotalAmount(),
                order.getNotes(),
                order.getSlaDeadline(),
                itemResponses,
                reservations,
                order.getCreatedAt(),
                order.getUpdatedAt());
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return com.kainazi.one.web.PageSorts.desc("orderDate");
        }
        String[] parts = sort.split(",");
        String property = parts[0].trim();
        Set<String> allowed = Set.of("orderDate", "createdAt", "totalAmount", "internalOrderNumber", "status", "slaDeadline");
        if (!allowed.contains(property)) {
            throw new ApiException(400, "Unsupported sort field");
        }
        Sort.Direction direction = parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        return com.kainazi.one.web.PageSorts.by(direction, property);
    }

    private void validateOptionalBilling(OrderDtos.OptionalAddressDto billing) {
        if (billing == null) {
            return;
        }
        boolean any = notBlank(billing.line1())
                || notBlank(billing.line2())
                || notBlank(billing.city())
                || notBlank(billing.state())
                || notBlank(billing.postalCode())
                || notBlank(billing.country());
        if (!any) {
            return;
        }
        if (!notBlank(billing.line1())
                || !notBlank(billing.city())
                || !notBlank(billing.state())
                || !notBlank(billing.postalCode())
                || !notBlank(billing.country())) {
            throw new ApiException(400, "Billing address is incomplete");
        }
    }

    private void requirePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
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

    private boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private record AggregateLine(UUID skuId, UUID warehouseId, int quantity) {
    }
}
