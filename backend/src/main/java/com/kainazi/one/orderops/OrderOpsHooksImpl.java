package com.kainazi.one.orderops;

import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.order.OrderItem;
import com.kainazi.one.order.OrderOpsHooks;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderOpsHooksImpl implements OrderOpsHooks {

    private final OrderActivityService activity;
    private final OrderExceptionRepository exceptions;
    private final FulfillmentBatchService batches;
    private final OrderService orders;
    private final WarehouseService warehouses;
    private final FulfillmentService fulfillments;

    public OrderOpsHooksImpl(
            OrderActivityService activity,
            OrderExceptionRepository exceptions,
            FulfillmentBatchService batches,
            @Lazy OrderService orders,
            WarehouseService warehouses,
            @Lazy FulfillmentService fulfillments) {
        this.activity = activity;
        this.exceptions = exceptions;
        this.batches = batches;
        this.orders = orders;
        this.warehouses = warehouses;
        this.fulfillments = fulfillments;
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
            List<OrderItem> lines = orders.itemsForOrderOrEmpty(orderId);
            UUID warehouseId = lines.isEmpty() ? null : lines.get(0).getWarehouseId();
            String warehouseName = warehouseId == null ? null : warehouses.findName(warehouseId).orElse(null);
            String fulfillmentStatus = fulfillments.latestFulfillmentStatus(orderId);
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
    public void assignWarehouse(UUID orderId, UUID warehouseId) {
        orders.assignWarehouse(orderId, warehouseId);
    }

    @Override
    public void addToBatch(UUID orderId, UUID batchId) {
        batches.enroll(batchId, orderId);
    }

    @Override
    public Optional<String> previewAssignWarehouse(UUID orderId, UUID warehouseId) {
        try {
            orders.assertWarehouseAssignable(orderId, warehouseId);
            return Optional.empty();
        } catch (ApiException ex) {
            return Optional.of(ex.getMessage());
        }
    }

    @Override
    public Optional<String> previewAddToBatch(UUID orderId, UUID batchId) {
        return batches.previewEnroll(orderId, batchId);
    }
}
