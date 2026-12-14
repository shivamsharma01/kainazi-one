package com.kainazi.one.returns;

import com.kainazi.one.fulfillment.FulfillmentDtos;
import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.inventory.InventoryDtos;
import com.kainazi.one.inventory.InventoryLockKeys;
import com.kainazi.one.inventory.InventoryMovementType;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReturnService {

    private final SalesReturnRepository returns;
    private final ReturnItemRepository items;
    private final ReturnStatusHistoryRepository history;
    private final ReturnItemHistoryRepository itemHistory;
    private final OrderService orders;
    private final FulfillmentService fulfillments;
    private final InventoryService inventory;
    private final WarehouseService warehouses;

    public ReturnService(
            SalesReturnRepository returns,
            ReturnItemRepository items,
            ReturnStatusHistoryRepository history,
            ReturnItemHistoryRepository itemHistory,
            OrderService orders,
            FulfillmentService fulfillments,
            InventoryService inventory,
            WarehouseService warehouses) {
        this.returns = returns;
        this.items = items;
        this.history = history;
        this.itemHistory = itemHistory;
        this.orders = orders;
        this.fulfillments = fulfillments;
        this.inventory = inventory;
        this.warehouses = warehouses;
    }

    @Transactional(readOnly = true)
    public long countByStatuses(java.util.Collection<ReturnStatus> statuses) {
        return returns.countByTenantIdAndStatusIn(TenantContext.tenantId(), statuses);
    }

    @Transactional(readOnly = true)
    public ReturnDtos.ReturnPageResponse list(
            String q,
            ReturnType returnType,
            ReturnStatus status,
            UUID warehouseId,
            Instant fromDate,
            Instant toDate,
            int page,
            int size) {
        requirePage(page, size);
        Page<SalesReturn> result = returns.search(
                TenantContext.tenantId(),
                normalize(q),
                returnType,
                status,
                warehouseId,
                fromDate,
                toDate,
                PageRequest.of(page, size, PageSorts.desc("createdAt")));
        List<ReturnDtos.ReturnSummaryResponse> summaries = new ArrayList<>();
        for (SalesReturn salesReturn : result.getContent()) {
            summaries.add(toSummary(salesReturn, items.findByReturnIdAndTenantIdOrderByCreatedAtAsc(
                    salesReturn.getId(), salesReturn.getTenantId())));
        }
        return new ReturnDtos.ReturnPageResponse(
                summaries, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ReturnDtos.ReturnResponse get(UUID id) {
        return toDetail(requireReturn(id));
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.StatusHistoryResponse> history(UUID id) {
        requireReturn(id);
        return history.findByReturnIdAndTenantIdOrderByCreatedAtAsc(id, TenantContext.tenantId()).stream()
                .map(entry -> new ReturnDtos.StatusHistoryResponse(
                        entry.getId(),
                        entry.getPreviousStatus(),
                        entry.getNewStatus(),
                        entry.getReason(),
                        entry.getPerformedByUserId(),
                        entry.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ReturnDtos.EligibilityResponse eligibility(UUID orderId) {
        OrderDtos.OrderResponse order = orders.get(orderId);
        List<ReturnDtos.EligibilityItemResponse> lines = new ArrayList<>();
        for (OrderDtos.OrderItemResponse item : order.items()) {
            int dispatched = fulfillments.dispatchedQuantityForOrderItem(item.id());
            int already = items.sumActiveRequestedForOrderItem(TenantContext.tenantId(), item.id());
            lines.add(new ReturnDtos.EligibilityItemResponse(
                    item.id(),
                    item.skuId(),
                    item.warehouseId(),
                    item.quantity(),
                    dispatched,
                    already,
                    Math.max(0, dispatched - already)));
        }
        return new ReturnDtos.EligibilityResponse(order.id(), order.internalOrderNumber(), lines);
    }

    @Transactional
    public ReturnDtos.ReturnResponse createCustomerReturn(UUID orderId, ReturnDtos.CreateCustomerReturnRequest request) {
        OrderDtos.OrderResponse order = orders.get(orderId);
        if (request.items() == null || request.items().isEmpty()) {
            throw new ApiException(400, "At least one return item is required");
        }
        Map<UUID, OrderDtos.OrderItemResponse> orderItems = new HashMap<>();
        for (OrderDtos.OrderItemResponse item : order.items()) {
            orderItems.put(item.id(), item);
        }
        UUID fulfillmentId = request.fulfillmentId();
        if (fulfillmentId != null) {
            FulfillmentDtos.FulfillmentResponse fulfillment = fulfillments.get(fulfillmentId);
            if (!fulfillment.orderId().equals(orderId)) {
                throw new ApiException(400, "Fulfillment does not belong to this order");
            }
        }

        Instant now = Instant.now();
        UUID tenantId = TenantContext.tenantId();
        UUID returnId = UUID.randomUUID();
        SalesReturn salesReturn = new SalesReturn(
                returnId,
                tenantId,
                nextNumber(tenantId),
                orderId,
                fulfillmentId,
                null,
                ReturnType.CUSTOMER_RETURN,
                ReturnStatus.REQUESTED,
                requireText(request.reason(), "Return reason is required"),
                blankToNull(request.notes()),
                TenantContext.userId(),
                now);
        returns.save(salesReturn);
        recordHistory(salesReturn, null, ReturnStatus.REQUESTED, request.reason(), now);

        for (ReturnDtos.CreateReturnItemRequest line : request.items()) {
            OrderDtos.OrderItemResponse orderItem = orderItems.get(line.orderItemId());
            if (orderItem == null) {
                throw new ApiException(400, "Order item does not belong to this order");
            }
            assertEligible(orderItem.id(), line.quantity());
            items.save(new ReturnItem(
                    UUID.randomUUID(),
                    tenantId,
                    returnId,
                    orderItem.id(),
                    orderItem.skuId(),
                    orderItem.warehouseId(),
                    line.quantity(),
                    blankToNull(line.reason()),
                    now));
        }
        return toDetail(salesReturn);
    }

    @Transactional
    public ReturnDtos.ReturnResponse createRto(UUID shipmentId, ReturnDtos.CreateRtoRequest request) {
        FulfillmentDtos.ShipmentResponse shipment = fulfillments.getShipment(shipmentId);
        requireRtoEligibleShipment(shipment);
        UUID tenantId = TenantContext.tenantId();
        if (returns.existsByTenantIdAndShipmentIdAndReturnType(tenantId, shipmentId, ReturnType.RTO)) {
            throw new ApiException(409, "An RTO already exists for this shipment");
        }
        FulfillmentDtos.FulfillmentResponse fulfillment = fulfillments.get(shipment.fulfillmentId());
        OrderDtos.OrderResponse order = orders.get(fulfillment.orderId());
        List<FulfillmentDtos.ShipmentLine> shipmentLines = fulfillments.linesForShipment(shipmentId);
        if (shipmentLines.isEmpty()) {
            throw new ApiException(409, "Shipment has no dispatch lines to return");
        }

        Map<UUID, Integer> requestedByOrderItem = new LinkedHashMap<>();
        if (request.items() == null || request.items().isEmpty()) {
            for (FulfillmentDtos.ShipmentLine line : shipmentLines) {
                requestedByOrderItem.merge(line.orderItemId(), line.quantity(), Integer::sum);
            }
        } else {
            Map<UUID, Integer> shipmentQty = new HashMap<>();
            for (FulfillmentDtos.ShipmentLine line : shipmentLines) {
                shipmentQty.merge(line.orderItemId(), line.quantity(), Integer::sum);
            }
            Map<UUID, OrderDtos.OrderItemResponse> orderItems = new HashMap<>();
            for (OrderDtos.OrderItemResponse item : order.items()) {
                orderItems.put(item.id(), item);
            }
            for (ReturnDtos.CreateReturnItemRequest line : request.items()) {
                if (!orderItems.containsKey(line.orderItemId())) {
                    throw new ApiException(400, "Order item does not belong to this order");
                }
                int onShipment = shipmentQty.getOrDefault(line.orderItemId(), 0);
                if (line.quantity() > onShipment) {
                    throw new ApiException(409, "RTO quantity exceeds shipment quantity for an order item");
                }
                requestedByOrderItem.put(line.orderItemId(), line.quantity());
            }
        }

        Instant now = Instant.now();
        UUID returnId = UUID.randomUUID();
        SalesReturn salesReturn = new SalesReturn(
                returnId,
                tenantId,
                nextNumber(tenantId),
                order.id(),
                fulfillment.id(),
                shipmentId,
                ReturnType.RTO,
                ReturnStatus.IN_TRANSIT,
                requireText(request.reason(), "Return reason is required"),
                blankToNull(request.notes()),
                TenantContext.userId(),
                now);
        try {
            returns.saveAndFlush(salesReturn);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(409, "An RTO already exists for this shipment");
        }
        recordHistory(salesReturn, null, ReturnStatus.IN_TRANSIT, request.reason(), now);

        Map<UUID, OrderDtos.OrderItemResponse> orderItems = new HashMap<>();
        for (OrderDtos.OrderItemResponse item : order.items()) {
            orderItems.put(item.id(), item);
        }
        for (Map.Entry<UUID, Integer> entry : requestedByOrderItem.entrySet()) {
            OrderDtos.OrderItemResponse orderItem = orderItems.get(entry.getKey());
            assertEligible(orderItem.id(), entry.getValue());
            items.save(new ReturnItem(
                    UUID.randomUUID(),
                    tenantId,
                    returnId,
                    orderItem.id(),
                    orderItem.skuId(),
                    orderItem.warehouseId(),
                    entry.getValue(),
                    null,
                    now));
        }
        return toDetail(salesReturn);
    }

    private void requireRtoEligibleShipment(FulfillmentDtos.ShipmentResponse shipment) {
        String status = shipment.status() == null ? "" : shipment.status().trim().toUpperCase();
        if ("DELIVERED".equals(status)) {
            throw new ApiException(409, "Cannot create RTO for a delivered shipment");
        }
        if ("CANCELLED".equals(status)) {
            throw new ApiException(409, "Cannot create RTO for a cancelled shipment");
        }
        String booking = shipment.bookingStatus() == null ? "" : shipment.bookingStatus().trim().toUpperCase();
        if ("CANCELLED".equals(booking) && "CANCELLED".equals(status)) {
            throw new ApiException(409, "Cannot create RTO for a cancelled shipment");
        }
    }

    @Transactional
    public ReturnDtos.ReturnResponse approve(UUID id, ReturnDtos.TransitionRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        if (salesReturn.getReturnType() != ReturnType.CUSTOMER_RETURN) {
            throw new ApiException(409, "Only customer returns require approval");
        }
        Instant now = Instant.now();
        transition(salesReturn, ReturnStatus.APPROVED, blankToNull(request == null ? null : request.reason()), now);
        return toDetail(salesReturn);
    }

    @Transactional
    public ReturnDtos.ReturnResponse markInTransit(UUID id, ReturnDtos.TransitionRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        Instant now = Instant.now();
        transition(salesReturn, ReturnStatus.IN_TRANSIT, blankToNull(request == null ? null : request.reason()), now);
        return toDetail(salesReturn);
    }

    @Transactional
    public ReturnDtos.ReturnResponse reject(UUID id, ReturnDtos.RejectRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        Instant now = Instant.now();
        transition(salesReturn, ReturnStatus.REJECTED, requireText(request.reason(), "Rejection reason is required"), now);
        return toDetail(salesReturn);
    }

    @Transactional
    public ReturnDtos.ReturnResponse cancel(UUID id, ReturnDtos.CancelRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        Instant now = Instant.now();
        transition(salesReturn, ReturnStatus.CANCELLED, requireText(request.reason(), "Cancellation reason is required"), now);
        return toDetail(salesReturn);
    }

    @Transactional
    public ReturnDtos.ReturnResponse receive(UUID id, ReturnDtos.ReceiveRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        if (salesReturn.getStatus() != ReturnStatus.IN_TRANSIT) {
            throw new ApiException(409, "Only in-transit returns can be received");
        }
        warehouses.requireActiveWarehouse(request.receivingWarehouseId());
        Instant now = Instant.now();
        Map<UUID, ReturnItem> byId = indexItems(salesReturn.getId());
        if (request.items().size() != byId.size()) {
            throw new ApiException(400, "Receiving must include every return item");
        }
        for (ReturnDtos.ReceiveItemRequest line : request.items()) {
            ReturnItem item = byId.get(line.returnItemId());
            if (item == null) {
                throw new ApiException(400, "Return item does not belong to this return");
            }
            // Duplicate receipt: once received quantities are set under IN_TRANSIT→RECEIVED, status lock blocks
            // a second receive. Guard item-level rewrites if somehow still IN_TRANSIT.
            if (item.getReceivedQuantity() > 0) {
                throw new ApiException(409, "Return item has already been received");
            }
            try {
                item.receive(line.receivedQuantity(), request.receivingWarehouseId(), now);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(400, ex.getMessage());
            }
            items.save(item);
            itemHistory.save(new ReturnItemHistory(
                    UUID.randomUUID(),
                    salesReturn.getTenantId(),
                    salesReturn.getId(),
                    item.getId(),
                    ReturnItemEventType.RECEIVE,
                    null,
                    item.getReceivedQuantity(),
                    null,
                    null,
                    null,
                    null,
                    TenantContext.userId(),
                    now));
        }
        transition(salesReturn, ReturnStatus.RECEIVED, "Goods received", now);
        return toDetail(salesReturn);
    }

    /**
     * Inspection policy: once a return item has been restocked, its accepted/rejected quantities,
     * disposition, and receiving warehouse are immutable. Corrections require a separate compensating
     * InventoryService.writeOff (or future compensating restock) — historical movements are never rewritten.
     */
    @Transactional
    public ReturnDtos.ReturnResponse inspect(UUID id, ReturnDtos.InspectRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        if (salesReturn.getStatus() != ReturnStatus.RECEIVED && salesReturn.getStatus() != ReturnStatus.INSPECTING) {
            throw new ApiException(409, "Only received returns can be inspected");
        }
        Instant now = Instant.now();
        Map<UUID, ReturnItem> byId = indexItems(salesReturn.getId());
        // Process lines in (skuId, warehouseId) order so multi-line restocks cannot invert locks.
        List<ReturnDtos.InspectItemRequest> orderedLines = request.items().stream()
                .sorted(Comparator.comparing(
                        (ReturnDtos.InspectItemRequest line) -> {
                            ReturnItem item = byId.get(line.returnItemId());
                            if (item == null) {
                                return InventoryLockKeys.of(new UUID(0, 0), new UUID(0, 0));
                            }
                            UUID warehouseId = line.receivingWarehouseId() != null
                                    ? line.receivingWarehouseId()
                                    : item.getReceivingWarehouseId() != null
                                            ? item.getReceivingWarehouseId()
                                            : item.getWarehouseId();
                            return InventoryLockKeys.of(item.getSkuId(), warehouseId);
                        },
                        InventoryLockKeys.ORDER))
                .toList();
        for (ReturnDtos.InspectItemRequest line : orderedLines) {
            ReturnItem item = byId.get(line.returnItemId());
            if (item == null) {
                throw new ApiException(400, "Return item does not belong to this return");
            }
            if (item.getRestockedQuantity() > 0) {
                boolean unchanged = item.getDisposition() == line.disposition()
                        && item.getAcceptedQuantity() == line.acceptedQuantity()
                        && item.getRejectedQuantity() == line.rejectedQuantity()
                        && line.restockQuantity() == 0;
                if (!unchanged) {
                    throw new ApiException(
                            409,
                            "Restocked return items are immutable; disposition and quantities cannot be changed");
                }
                continue;
            }
            if (item.getReceivedQuantity() <= 0 && (line.acceptedQuantity() > 0 || line.rejectedQuantity() > 0)) {
                throw new ApiException(409, "Cannot inspect quantities when nothing was received");
            }
            UUID receivingWarehouseId = line.receivingWarehouseId() != null
                    ? line.receivingWarehouseId()
                    : item.getReceivingWarehouseId() != null ? item.getReceivingWarehouseId() : item.getWarehouseId();
            warehouses.requireActiveWarehouse(receivingWarehouseId);

            if (line.disposition() == ReturnDisposition.RESTOCK) {
                if (line.restockQuantity() < 0 || line.restockQuantity() > line.acceptedQuantity()) {
                    throw new ApiException(400, "Restock quantity cannot exceed accepted quantity");
                }
            } else if (line.restockQuantity() != 0) {
                throw new ApiException(400, "Only RESTOCK disposition may restock inventory");
            }

            try {
                item.inspect(
                        line.acceptedQuantity(),
                        line.rejectedQuantity(),
                        line.disposition(),
                        blankToNull(line.inspectionNotes()),
                        receivingWarehouseId,
                        now);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(409, ex.getMessage());
            }

            if (line.disposition() == ReturnDisposition.RESTOCK && line.restockQuantity() > 0) {
                if (item.getRestockedQuantity() > 0) {
                    throw new ApiException(409, "Return item has already been restocked");
                }
                InventoryMovementType movementType = salesReturn.getReturnType() == ReturnType.RTO
                        ? InventoryMovementType.RTO_RESTOCK
                        : InventoryMovementType.CUSTOMER_RETURN;
                // Per-item reference keeps multi-line restocks unique and idempotent.
                String restockRef = salesReturn.getId() + ":" + item.getId();
                inventory.restock(new InventoryDtos.RestockRequest(
                        item.getSkuId(),
                        receivingWarehouseId,
                        line.restockQuantity(),
                        movementType,
                        restockRef,
                        "Return restock " + salesReturn.getReturnNumber()));
                try {
                    item.markRestocked(line.restockQuantity(), now);
                } catch (IllegalArgumentException ex) {
                    throw new ApiException(409, ex.getMessage());
                }
                itemHistory.save(new ReturnItemHistory(
                        UUID.randomUUID(),
                        salesReturn.getTenantId(),
                        salesReturn.getId(),
                        item.getId(),
                        ReturnItemEventType.RESTOCK,
                        line.disposition(),
                        item.getReceivedQuantity(),
                        item.getAcceptedQuantity(),
                        item.getRejectedQuantity(),
                        item.getRestockedQuantity(),
                        blankToNull(line.inspectionNotes()),
                        TenantContext.userId(),
                        now));
            }

            items.save(item);
            itemHistory.save(new ReturnItemHistory(
                    UUID.randomUUID(),
                    salesReturn.getTenantId(),
                    salesReturn.getId(),
                    item.getId(),
                    ReturnItemEventType.INSPECT,
                    item.getDisposition(),
                    item.getReceivedQuantity(),
                    item.getAcceptedQuantity(),
                    item.getRejectedQuantity(),
                    item.getRestockedQuantity(),
                    blankToNull(line.inspectionNotes()),
                    TenantContext.userId(),
                    now));
        }
        transition(salesReturn, ReturnStatus.INSPECTING, "Inspection recorded", now);
        return toDetail(salesReturn);
    }

    @Transactional
    public ReturnDtos.ReturnResponse complete(UUID id, ReturnDtos.TransitionRequest request) {
        SalesReturn salesReturn = requireReturnForUpdate(id);
        if (salesReturn.getStatus() == ReturnStatus.COMPLETED) {
            throw new ApiException(409, "Return is already completed");
        }
        List<ReturnItem> returnItems =
                items.findByReturnIdAndTenantIdOrderByCreatedAtAsc(salesReturn.getId(), salesReturn.getTenantId());
        for (ReturnItem item : returnItems) {
            if (item.getDisposition() == null) {
                throw new ApiException(409, "All return items must be inspected before completion");
            }
            if (!ReturnQuantities.isFullyInspected(
                    item.getReceivedQuantity(), item.getAcceptedQuantity(), item.getRejectedQuantity())) {
                throw new ApiException(
                        409,
                        "Received quantity must be fully accounted for by accepted and rejected dispositions");
            }
            if (item.getDisposition() == ReturnDisposition.RESTOCK
                    && item.getAcceptedQuantity() > 0
                    && item.getRestockedQuantity() != item.getAcceptedQuantity()) {
                throw new ApiException(
                        409, "RESTOCK disposition requires restocked quantity to equal accepted quantity");
            }
        }
        Instant now = Instant.now();
        try {
            transition(salesReturn, ReturnStatus.COMPLETED, blankToNull(request == null ? null : request.reason()), now);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw new ApiException(409, "Return was updated concurrently; retry the completion");
        }
        return toDetail(salesReturn);
    }

    private void assertEligible(UUID orderItemId, int quantity) {
        int dispatched = fulfillments.dispatchedQuantityForOrderItem(orderItemId);
        int already = items.sumActiveRequestedForOrderItem(TenantContext.tenantId(), orderItemId);
        int eligible = dispatched - already;
        if (quantity > eligible) {
            throw new ApiException(
                    409,
                    "Return quantity exceeds eligible dispatched quantity (eligible=" + Math.max(0, eligible) + ")");
        }
        if (dispatched <= 0) {
            throw new ApiException(409, "No dispatched quantity is available to return for this order item");
        }
    }

    private Map<UUID, ReturnItem> indexItems(UUID returnId) {
        Map<UUID, ReturnItem> byId = new HashMap<>();
        for (ReturnItem item :
                items.findByReturnIdAndTenantIdOrderByCreatedAtAsc(returnId, TenantContext.tenantId())) {
            byId.put(item.getId(), item);
        }
        return byId;
    }

    private SalesReturn requireReturn(UUID id) {
        return returns.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Return not found"));
    }

    private SalesReturn requireReturnForUpdate(UUID id) {
        return returns.findForUpdate(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Return not found"));
    }

    private void transition(SalesReturn salesReturn, ReturnStatus next, String reason, Instant now) {
        ReturnStatus previous = salesReturn.getStatus();
        if (previous == next && next == ReturnStatus.INSPECTING) {
            salesReturn.transitionTo(next, now);
            returns.save(salesReturn);
            return;
        }
        salesReturn.transitionTo(next, now);
        returns.save(salesReturn);
        recordHistory(salesReturn, previous, next, reason, now);
    }

    private void recordHistory(
            SalesReturn salesReturn, ReturnStatus previous, ReturnStatus next, String reason, Instant createdAt) {
        history.save(new ReturnStatusHistory(
                UUID.randomUUID(),
                salesReturn.getTenantId(),
                salesReturn.getId(),
                previous,
                next,
                reason,
                TenantContext.userId(),
                createdAt));
    }

    private String nextNumber(UUID tenantId) {
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "RET-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase()
                    + "-" + Integer.toString((int) (Math.random() * 0xFFF), 36).toUpperCase();
            if (!returns.existsByTenantIdAndReturnNumber(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new ApiException(500, "Could not allocate a return number");
    }

    private ReturnDtos.ReturnSummaryResponse toSummary(SalesReturn salesReturn, List<ReturnItem> returnItems) {
        OrderDtos.OrderResponse order = orders.get(salesReturn.getOrderId());
        return new ReturnDtos.ReturnSummaryResponse(
                salesReturn.getId(),
                salesReturn.getOrderId(),
                order.internalOrderNumber(),
                salesReturn.getReturnNumber(),
                salesReturn.getReturnType(),
                salesReturn.getStatus(),
                salesReturn.getReason(),
                salesReturn.getFulfillmentId(),
                salesReturn.getShipmentId(),
                returnItems.stream().mapToInt(ReturnItem::getRequestedQuantity).sum(),
                returnItems.stream().mapToInt(ReturnItem::getReceivedQuantity).sum(),
                returnItems.stream().mapToInt(ReturnItem::getRestockedQuantity).sum(),
                salesReturn.getCreatedAt(),
                salesReturn.getUpdatedAt());
    }

    private ReturnDtos.ReturnResponse toDetail(SalesReturn salesReturn) {
        List<ReturnItem> returnItems =
                items.findByReturnIdAndTenantIdOrderByCreatedAtAsc(salesReturn.getId(), salesReturn.getTenantId());
        OrderDtos.OrderResponse order = orders.get(salesReturn.getOrderId());
        List<InventoryDtos.MovementResponse> movements = new ArrayList<>();
        for (ReturnItem item : returnItems) {
            if (item.getRestockedQuantity() > 0) {
                movements.addAll(inventory
                        .listMovements(null, null, null, salesReturn.getId() + ":" + item.getId(), 0, 20)
                        .items());
            }
        }
        return new ReturnDtos.ReturnResponse(
                salesReturn.getId(),
                salesReturn.getTenantId(),
                salesReturn.getOrderId(),
                order.internalOrderNumber(),
                salesReturn.getReturnNumber(),
                salesReturn.getReturnType(),
                salesReturn.getStatus(),
                salesReturn.getReason(),
                salesReturn.getNotes(),
                salesReturn.getFulfillmentId(),
                salesReturn.getShipmentId(),
                returnItems.stream().map(this::toItem).toList(),
                movements,
                salesReturn.getCreatedAt(),
                salesReturn.getUpdatedAt(),
                salesReturn.getReceivedAt(),
                salesReturn.getCompletedAt());
    }

    private ReturnDtos.ReturnItemResponse toItem(ReturnItem item) {
        return new ReturnDtos.ReturnItemResponse(
                item.getId(),
                item.getOrderItemId(),
                item.getSkuId(),
                item.getWarehouseId(),
                item.getReceivingWarehouseId(),
                item.getRequestedQuantity(),
                item.getReceivedQuantity(),
                item.getAcceptedQuantity(),
                item.getRejectedQuantity(),
                item.getRestockedQuantity(),
                item.getReason(),
                item.getInspectionNotes(),
                item.getDisposition(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

    private void requirePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "page must be >= 0 and size between 1 and 100");
        }
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String requireText(String value, String message) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            throw new ApiException(400, message);
        }
        return normalized;
    }
}
