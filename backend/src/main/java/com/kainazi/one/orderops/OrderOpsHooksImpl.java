package com.kainazi.one.orderops;

import com.kainazi.one.fulfillment.Fulfillment;
import com.kainazi.one.fulfillment.FulfillmentRepository;
import com.kainazi.one.fulfillment.FulfillmentStatus;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.order.OrderItem;
import com.kainazi.one.order.OrderItemRepository;
import com.kainazi.one.order.OrderOpsHooks;
import com.kainazi.one.order.OrderStatus;
import com.kainazi.one.order.SalesOrder;
import com.kainazi.one.order.SalesOrderRepository;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderOpsHooksImpl implements OrderOpsHooks {

    private final OrderActivityService activity;
    private final OrderExceptionRepository exceptions;
    private final FulfillmentBatchService batches;
    private final SalesOrderRepository orders;
    private final OrderItemRepository items;
    private final WarehouseService warehouses;
    private final FulfillmentRepository fulfillments;
    private final InventoryService inventory;

    public OrderOpsHooksImpl(
            OrderActivityService activity,
            OrderExceptionRepository exceptions,
            FulfillmentBatchService batches,
            SalesOrderRepository orders,
            OrderItemRepository items,
            WarehouseService warehouses,
            FulfillmentRepository fulfillments,
            InventoryService inventory) {
        this.activity = activity;
        this.exceptions = exceptions;
        this.batches = batches;
        this.orders = orders;
        this.items = items;
        this.warehouses = warehouses;
        this.fulfillments = fulfillments;
        this.inventory = inventory;
    }

    @Override
    public void recordActivity(UUID orderId, String eventType, Map<String, String> metadata) {
        activity.record(orderId, eventType, metadata);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, OrderListExtras> enrichSummaries(List<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.tenantId();
        Map<UUID, OrderListExtras> result = new HashMap<>();
        List<UUID> openExceptionOrders = exceptions.findOpenOrderIds(tenantId, orderIds);
        Map<UUID, FulfillmentBatchService.Membership> memberships = batches.activeMemberships(orderIds);
        for (UUID orderId : orderIds) {
            List<OrderItem> lines = items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId);
            UUID warehouseId = lines.isEmpty() ? null : lines.get(0).getWarehouseId();
            String warehouseName = null;
            if (warehouseId != null) {
                try {
                    warehouseName = warehouses.get(warehouseId).name();
                } catch (RuntimeException ignored) {
                    warehouseName = null;
                }
            }
            List<Fulfillment> orderFulfillments =
                    fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(tenantId, orderId);
            String fulfillmentStatus = orderFulfillments.isEmpty()
                    ? null
                    : orderFulfillments.get(orderFulfillments.size() - 1).getStatus().name();
            FulfillmentBatchService.Membership membership = memberships.get(orderId);
            result.put(
                    orderId,
                    new OrderListExtras(
                            warehouseId,
                            warehouseName,
                            fulfillmentStatus,
                            openExceptionOrders.contains(orderId),
                            membership == null ? null : membership.batchId(),
                            membership == null ? null : membership.batchNumber()));
        }
        return result;
    }

    @Override
    @Transactional
    public void assignWarehouse(UUID orderId, UUID warehouseId) {
        SalesOrder order = orders
                .findByIdAndTenantIdForUpdate(orderId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Order not found"));
        assertWarehouseAssignable(order, orderId);
        warehouses.requireActiveWarehouse(warehouseId);
        List<OrderItem> lines =
                items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, TenantContext.tenantId());
        for (OrderItem line : lines) {
            line.assignWarehouse(warehouseId);
        }
        items.saveAll(lines);
        order.assignSlaDeadline(order.getSlaDeadline(), Instant.now());
        orders.save(order);
    }

    @Override
    public void addToBatch(UUID orderId, UUID batchId) {
        batches.enroll(batchId, orderId);
    }

    @Override
    public Optional<String> previewAssignWarehouse(UUID orderId, UUID warehouseId) {
        try {
            SalesOrder order = orders
                    .findByIdAndTenantId(orderId, TenantContext.tenantId())
                    .orElseThrow(() -> new ApiException(404, "Order not found"));
            assertWarehouseAssignable(order, orderId);
            warehouses.requireActiveWarehouse(warehouseId);
            return Optional.empty();
        } catch (ApiException ex) {
            return Optional.of(ex.getMessage());
        }
    }

    private void assertWarehouseAssignable(SalesOrder order, UUID orderId) {
        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.ON_HOLD) {
            throw new ApiException(409, "Warehouse can only be assigned for NEW or ON_HOLD orders");
        }
        if (!inventory.listActiveReservationsForReference(orderId.toString()).isEmpty()) {
            throw new ApiException(409, "Cannot reassign warehouse while stock is reserved for this order");
        }
        boolean openFulfillment = fulfillments
                .findByTenantIdAndOrderIdOrderByCreatedAtAsc(TenantContext.tenantId(), orderId)
                .stream()
                .anyMatch(f -> f.getStatus() != FulfillmentStatus.CANCELLED);
        if (openFulfillment) {
            throw new ApiException(409, "Cannot reassign warehouse while fulfillment work exists for this order");
        }
    }

    @Override
    public Optional<String> previewAddToBatch(UUID orderId, UUID batchId) {
        return batches.previewEnroll(orderId, batchId);
    }
}
