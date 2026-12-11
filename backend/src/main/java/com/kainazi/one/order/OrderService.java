package com.kainazi.one.order;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.inventory.InventoryDtos;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.product.ProductDtos;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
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
    private final OrderService self;

    public OrderService(
            SalesOrderRepository orders,
            OrderItemRepository items,
            OrderStatusHistoryRepository history,
            ChannelConnectionService channels,
            ProductService products,
            WarehouseService warehouses,
            InventoryService inventory,
            @Lazy OrderService self) {
        this.orders = orders;
        this.items = items;
        this.history = history;
        this.channels = channels;
        this.products = products;
        this.warehouses = warehouses;
        this.inventory = inventory;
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
        requirePage(page, size);
        if (channelConnectionId != null) {
            channels.requireOwnedConnection(channelConnectionId);
        }
        PageRequest pageable = PageRequest.of(page, size, parseSort(sort));
        Page<SalesOrder> result = orders.search(
                TenantContext.tenantId(),
                normalizeQuery(q),
                status,
                channelConnectionId,
                source,
                fromDate,
                toDate,
                pageable);
        Map<UUID, ChannelDtos.ChannelResponse> channelCache = new HashMap<>();
        List<OrderDtos.OrderSummaryResponse> summaries = result.getContent().stream()
                .map(order -> toSummary(order, channelCache))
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
            subtotal = subtotal.add(OrderMoney.lineGross(unitPrice, line.quantity()));
            createdItems.add(new OrderItem(
                    UUID.randomUUID(),
                    tenantId,
                    orderId,
                    sku.id(),
                    line.warehouseId(),
                    sku.sellerSkuCode(),
                    product.name(),
                    line.quantity(),
                    unitPrice,
                    discount,
                    tax,
                    lineTotal,
                    now));
        }

        BigDecimal total = OrderMoney.orderTotal(subtotal, discountAmount, taxAmount, shippingAmount);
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
            orders.save(order);
            items.saveAll(createdItems);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new ApiException(409, "An order with that external id already exists for this channel");
        }
        String reason = source == OrderSource.CHANNEL ? "Marketplace order imported" : "Order created";
        recordHistory(order, null, OrderStatus.NEW, reason, now);
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse confirm(UUID id, OrderDtos.TransitionRequest request) {
        SalesOrder order = requireOrder(id);
        OrderStatus previous = order.getStatus();
        OrderStatusTransitions.requireAllowed(previous, OrderStatus.CONFIRMED);
        Instant now = Instant.now();

        String reference = reservationReference(order.getId());
        if (!inventory.listActiveReservationsForReference(reference).isEmpty()) {
            throw new ApiException(409, "Stock is already reserved for this order");
        }
        Map<String, AggregateLine> aggregates = aggregateItems(order.getId(), order.getTenantId());
        for (AggregateLine line : aggregates.values()) {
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
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse hold(UUID id, OrderDtos.TransitionRequest request) {
        SalesOrder order = requireOrder(id);
        OrderStatus previous = order.getStatus();
        Instant now = Instant.now();
        order.transitionTo(OrderStatus.ON_HOLD, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.ON_HOLD, blankToNull(request == null ? null : request.reason()), now);
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse releaseHold(UUID id, OrderDtos.TransitionRequest request) {
        SalesOrder order = requireOrder(id);
        OrderStatus previous = order.getStatus();
        Instant now = Instant.now();
        order.transitionTo(OrderStatus.NEW, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.NEW, blankToNull(request == null ? null : request.reason()), now);
        return toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderResponse cancel(UUID id, OrderDtos.CancelRequest request) {
        SalesOrder order = requireOrder(id);
        OrderStatus previous = order.getStatus();
        OrderStatusTransitions.requireAllowed(previous, OrderStatus.CANCELLED);
        Instant now = Instant.now();
        String reason = requireText(request.reason(), "Cancellation reason is required");
        if (OrderStatusTransitions.releasesReservationsOnCancel(previous)) {
            // Only ACTIVE reservations are released; already consumed dispatch quantities stay deducted.
            inventory.releaseAllForReference(reservationReference(order.getId()), "Order cancelled: " + reason);
        }
        order.transitionTo(OrderStatus.CANCELLED, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.CANCELLED, reason, now);
        return toDetail(order);
    }

    @Transactional(readOnly = true)
    public OrderDtos.OrderResponse requireFulfillableOrder(UUID id) {
        SalesOrder order = requireOrder(id);
        if (!OrderStatusTransitions.canCreateFulfillment(order.getStatus())) {
            throw new ApiException(409, "Order is not eligible for fulfillment");
        }
        return toDetail(order);
    }

    @Transactional
    public void markProcessing(UUID orderId, String reason) {
        SalesOrder order = requireOrder(orderId);
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            return;
        }
        Instant now = Instant.now();
        OrderStatus previous = order.getStatus();
        order.transitionTo(OrderStatus.PROCESSING, now);
        orders.save(order);
        recordHistory(order, previous, OrderStatus.PROCESSING, blankToNull(reason), now);
    }

    @Transactional
    public void syncFulfillmentProgress(UUID orderId, int orderedQuantity, int dispatchedQuantity) {
        if (orderedQuantity < 1) {
            throw new ApiException(400, "Ordered quantity must be at least 1");
        }
        if (dispatchedQuantity < 0 || dispatchedQuantity > orderedQuantity) {
            throw new ApiException(400, "Dispatched quantity is invalid for the order");
        }
        SalesOrder order = requireOrder(orderId);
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

        Set<UUID> uniqueIds = new LinkedHashSet<>(request.orderIds());
        List<OrderDtos.BulkActionItemResult> results = new ArrayList<>();
        for (UUID orderId : uniqueIds) {
            try {
                OrderDtos.OrderResponse updated =
                        switch (request.action()) {
                            case CONFIRM -> self.confirm(orderId, new OrderDtos.TransitionRequest(request.reason()));
                            case HOLD -> self.hold(orderId, new OrderDtos.TransitionRequest(request.reason()));
                            case CANCEL -> self.cancel(orderId, new OrderDtos.CancelRequest(request.reason().trim()));
                        };
                results.add(new OrderDtos.BulkActionItemResult(
                        orderId, true, "OK", updated.status()));
            } catch (ApiException ex) {
                OrderStatus status = null;
                try {
                    status = self.get(orderId).status();
                } catch (RuntimeException ignored) {
                    // leave status null when order is missing
                }
                results.add(new OrderDtos.BulkActionItemResult(orderId, false, ex.getMessage(), status));
            } catch (RuntimeException ex) {
                results.add(new OrderDtos.BulkActionItemResult(orderId, false, "Unexpected error", null));
            }
        }
        return new OrderDtos.BulkActionResponse(results);
    }

    private Map<String, AggregateLine> aggregateItems(UUID orderId, UUID tenantId) {
        Map<String, AggregateLine> aggregates = new LinkedHashMap<>();
        for (OrderItem item : items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId)) {
            String key = item.getSkuId() + "#" + item.getWarehouseId();
            aggregates.merge(
                    key,
                    new AggregateLine(item.getSkuId(), item.getWarehouseId(), item.getQuantity()),
                    (left, right) -> new AggregateLine(
                            left.skuId(), left.warehouseId(), left.quantity() + right.quantity()));
        }
        return aggregates;
    }

    private SalesOrder requireOrder(UUID id) {
        return orders.findByIdAndTenantId(id, TenantContext.tenantId())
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
            SalesOrder order, Map<UUID, ChannelDtos.ChannelResponse> channelCache) {
        ChannelDtos.ChannelResponse channel =
                channelCache.computeIfAbsent(order.getChannelConnectionId(), channels::get);
        int itemCount = items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(order.getId(), order.getTenantId()).size();
        return new OrderDtos.OrderSummaryResponse(
                order.getId(),
                order.getChannelConnectionId(),
                channel.displayName(),
                order.getExternalOrderId(),
                order.getInternalOrderNumber(),
                order.getOrderSource(),
                order.getStatus(),
                order.getOrderDate(),
                order.getCustomerName(),
                order.getCurrency(),
                order.getTotalAmount(),
                itemCount,
                order.getCreatedAt(),
                order.getUpdatedAt());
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
                itemResponses,
                reservations,
                order.getCreatedAt(),
                order.getUpdatedAt());
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "orderDate");
        }
        String[] parts = sort.split(",");
        String property = parts[0].trim();
        Set<String> allowed = Set.of("orderDate", "createdAt", "totalAmount", "internalOrderNumber", "status");
        if (!allowed.contains(property)) {
            throw new ApiException(400, "Unsupported sort field");
        }
        Sort.Direction direction = parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;
        return Sort.by(direction, property);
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
