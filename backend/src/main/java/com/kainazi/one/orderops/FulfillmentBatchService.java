package com.kainazi.one.orderops;

import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderItem;
import com.kainazi.one.order.OrderItemRepository;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.order.OrderStatus;
import com.kainazi.one.order.SalesOrder;
import com.kainazi.one.order.SalesOrderRepository;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseDtos;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FulfillmentBatchService {

    private final FulfillmentBatchRepository batches;
    private final FulfillmentBatchOrderRepository members;
    private final SalesOrderRepository orders;
    private final OrderItemRepository items;
    private final OrderService orderService;
    private final WarehouseService warehouses;
    private final OrderActivityService activity;

    public FulfillmentBatchService(
            FulfillmentBatchRepository batches,
            FulfillmentBatchOrderRepository members,
            SalesOrderRepository orders,
            OrderItemRepository items,
            @Lazy OrderService orderService,
            WarehouseService warehouses,
            OrderActivityService activity) {
        this.batches = batches;
        this.members = members;
        this.orders = orders;
        this.items = items;
        this.orderService = orderService;
        this.warehouses = warehouses;
        this.activity = activity;
    }

    @Transactional
    public OrderOpsDtos.BatchResponse create(OrderOpsDtos.CreateBatchRequest request) {
        WarehouseDtos.WarehouseResponse warehouse = warehouses.requireActiveWarehouse(request.warehouseId());
        UUID tenantId = TenantContext.tenantId();
        Instant now = Instant.now();
        String number = nextBatchNumber(tenantId);
        FulfillmentBatch batch = new FulfillmentBatch(
                UUID.randomUUID(), tenantId, number, warehouse.id(), TenantContext.userId(), now);
        batches.save(batch);
        activity.record(null, "BATCH_CREATED", Map.of("batchId", batch.getId().toString(), "batchNumber", number));
        return toResponse(batch, warehouse.name(), 0);
    }

    @Transactional(readOnly = true)
    public OrderOpsDtos.BatchPageResponse list(BatchStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
        PageRequest pageable = PageRequest.of(page, size, PageSorts.desc("createdAt"));
        Page<FulfillmentBatch> result = status == null
                ? batches.findByTenantId(TenantContext.tenantId(), pageable)
                : batches.findByTenantIdAndStatus(TenantContext.tenantId(), status, pageable);
        List<OrderOpsDtos.BatchResponse> items = result.getContent().stream()
                .map(batch -> toResponse(
                        batch,
                        warehouseName(batch.getWarehouseId()),
                        (int) members.countByTenantIdAndBatchId(batch.getTenantId(), batch.getId())))
                .toList();
        return new OrderOpsDtos.BatchPageResponse(
                items, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderOpsDtos.BatchDetailResponse get(UUID id) {
        FulfillmentBatch batch = require(id);
        List<OrderOpsDtos.BatchMemberResponse> orderRows = new ArrayList<>();
        for (FulfillmentBatchOrder member :
                members.findByTenantIdAndBatchIdOrderByAddedAtAsc(batch.getTenantId(), batch.getId())) {
            SalesOrder order = orders
                    .findByIdAndTenantId(member.getOrderId(), batch.getTenantId())
                    .orElse(null);
            if (order == null) {
                continue;
            }
            orderRows.add(new OrderOpsDtos.BatchMemberResponse(
                    order.getId(),
                    order.getInternalOrderNumber(),
                    order.getExternalOrderId(),
                    order.getStatus().name(),
                    member.getAddedAt()));
        }
        return new OrderOpsDtos.BatchDetailResponse(
                toResponse(
                        batch,
                        warehouseName(batch.getWarehouseId()),
                        orderRows.size()),
                orderRows);
    }

    @Transactional
    public OrderOpsDtos.BatchDetailResponse addOrders(UUID batchId, List<UUID> orderIds) {
        FulfillmentBatch batch = require(batchId);
        if (batch.getStatus() != BatchStatus.OPEN) {
            throw new ApiException(409, "Orders can only be added to OPEN batches");
        }
        if (orderIds == null || orderIds.isEmpty()) {
            throw new ApiException(400, "At least one order id is required");
        }
        Instant now = Instant.now();
        for (UUID orderId : new LinkedHashSet<>(orderIds)) {
            enroll(batch, orderId, now);
        }
        return get(batchId);
    }

    @Transactional
    public void enroll(UUID batchId, UUID orderId) {
        FulfillmentBatch batch = require(batchId);
        enroll(batch, orderId, Instant.now());
    }

    private void enroll(FulfillmentBatch batch, UUID orderId, Instant now) {
        if (batch.getStatus() != BatchStatus.OPEN) {
            throw new ApiException(409, "Orders can only be added to OPEN batches");
        }
        OrderDtos.OrderResponse order = orderService.get(orderId);
        if (order.status() == OrderStatus.CANCELLED) {
            throw new ApiException(409, "Cancelled orders cannot join a batch");
        }
        List<OrderItem> lines =
                items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, TenantContext.tenantId());
        if (lines.isEmpty()) {
            throw new ApiException(409, "Order has no lines");
        }
        for (OrderItem line : lines) {
            if (!line.getWarehouseId().equals(batch.getWarehouseId())) {
                throw new ApiException(409, "Order warehouse does not match batch warehouse");
            }
        }
        if (!members.findActiveMemberships(TenantContext.tenantId(), orderId).isEmpty()) {
            throw new ApiException(409, "Order is already in an active batch");
        }
        if (members.findByTenantIdAndBatchIdAndOrderId(batch.getTenantId(), batch.getId(), orderId).isPresent()) {
            return;
        }
        members.save(new FulfillmentBatchOrder(
                UUID.randomUUID(), batch.getTenantId(), batch.getId(), orderId, now));
        activity.record(
                orderId,
                "ORDER_ADDED_TO_BATCH",
                Map.of("batchId", batch.getId().toString(), "batchNumber", batch.getBatchNumber()));
    }

    @Transactional
    public OrderOpsDtos.BatchDetailResponse removeOrder(UUID batchId, UUID orderId) {
        FulfillmentBatch batch = require(batchId);
        if (batch.getStatus() != BatchStatus.OPEN) {
            throw new ApiException(409, "Orders can only be removed from OPEN batches");
        }
        // Tenant-scoped order ownership before any mutation or activity.
        orderService.get(orderId);
        Optional<FulfillmentBatchOrder> membership =
                members.findByTenantIdAndBatchIdAndOrderId(batch.getTenantId(), batchId, orderId);
        if (membership.isEmpty()) {
            throw new ApiException(404, "Order is not in this batch");
        }
        members.deleteByTenantIdAndBatchIdAndOrderId(batch.getTenantId(), batchId, orderId);
        activity.record(
                orderId,
                "ORDER_REMOVED_FROM_BATCH",
                Map.of("batchId", batchId.toString()));
        return get(batchId);
    }

    @Transactional
    public OrderOpsDtos.BatchResponse start(UUID id) {
        FulfillmentBatch batch = require(id);
        if (batch.getStatus() != BatchStatus.OPEN) {
            throw new ApiException(409, "Only OPEN batches can start processing");
        }
        if (members.countByTenantIdAndBatchId(batch.getTenantId(), batch.getId()) < 1) {
            throw new ApiException(409, "Batch has no orders");
        }
        batch.start(Instant.now());
        batches.save(batch);
        return toResponse(batch, warehouseName(batch.getWarehouseId()), (int) members.countByTenantIdAndBatchId(batch.getTenantId(), batch.getId()));
    }

    @Transactional
    public OrderOpsDtos.BatchResponse complete(UUID id) {
        FulfillmentBatch batch = require(id);
        if (batch.getStatus() != BatchStatus.PROCESSING && batch.getStatus() != BatchStatus.OPEN) {
            throw new ApiException(409, "Batch cannot be completed from " + batch.getStatus());
        }
        batch.complete(Instant.now());
        batches.save(batch);
        return toResponse(batch, warehouseName(batch.getWarehouseId()), (int) members.countByTenantIdAndBatchId(batch.getTenantId(), batch.getId()));
    }

    @Transactional
    public OrderOpsDtos.BatchResponse cancel(UUID id) {
        FulfillmentBatch batch = require(id);
        if (batch.getStatus() == BatchStatus.COMPLETED) {
            throw new ApiException(409, "Completed batches cannot be cancelled");
        }
        batch.cancel(Instant.now());
        batches.save(batch);
        return toResponse(batch, warehouseName(batch.getWarehouseId()), (int) members.countByTenantIdAndBatchId(batch.getTenantId(), batch.getId()));
    }

    @Transactional
    public OrderOpsDtos.PicklistResponse picklist(UUID batchId) {
        FulfillmentBatch batch = require(batchId);
        Map<UUID, Agg> aggregates = new LinkedHashMap<>();
        for (FulfillmentBatchOrder member :
                members.findByTenantIdAndBatchIdOrderByAddedAtAsc(batch.getTenantId(), batch.getId())) {
            SalesOrder order = orders
                    .findByIdAndTenantId(member.getOrderId(), batch.getTenantId())
                    .orElse(null);
            if (order == null) {
                continue;
            }
            for (OrderItem line :
                    items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(order.getId(), batch.getTenantId())) {
                Agg agg = aggregates.computeIfAbsent(
                        line.getSkuId(),
                        id -> new Agg(line.getSkuId(), line.getSellerSkuCode(), line.getProductName()));
                agg.qty += line.getQuantity();
                agg.orderRefs.add(order.getInternalOrderNumber());
            }
        }
        List<OrderOpsDtos.PicklistLine> lines = aggregates.values().stream()
                .map(a -> new OrderOpsDtos.PicklistLine(
                        a.skuId,
                        a.sellerSkuCode,
                        a.productName,
                        a.qty,
                        a.orderRefs.size(),
                        List.copyOf(a.orderRefs),
                        "PENDING"))
                .toList();
        activity.record(
                null,
                "PICKLIST_GENERATED",
                Map.of("batchId", batch.getId().toString(), "lines", String.valueOf(lines.size())));
        return new OrderOpsDtos.PicklistResponse(
                batch.getId(),
                batch.getBatchNumber(),
                batch.getWarehouseId(),
                warehouseName(batch.getWarehouseId()),
                lines);
    }

    @Transactional(readOnly = true)
    public String picklistHtml(UUID batchId) {
        OrderOpsDtos.PicklistResponse picklist = picklist(batchId);
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Picklist ")
                .append(escape(picklist.batchNumber()))
                .append("</title><style>")
                .append("body{font-family:system-ui,sans-serif;padding:24px;color:#111}")
                .append("h1{font-size:1.35rem;margin:0 0 .35rem}")
                .append(".meta{color:#444;margin:0 0 1rem;font-size:.95rem}")
                .append("table{border-collapse:collapse;width:100%;table-layout:fixed}")
                .append("th,td{border:1px solid #bbb;padding:8px;text-align:left;vertical-align:top;")
                .append("word-break:break-word;overflow-wrap:anywhere}")
                .append("th{background:#f3f4f6}")
                .append("@media print{body{padding:0} nav,button,.no-print{display:none!important}}")
                .append("</style></head><body>");
        html.append("<h1>Picklist · ").append(escape(picklist.batchNumber())).append("</h1>");
        html.append("<p class=\"meta\">Warehouse: ")
                .append(escape(picklist.warehouseName()))
                .append(" · Generated for batch operations (not a carrier or marketplace shipping document)</p>");
        html.append("<table><thead><tr><th>Order refs</th><th>SKU</th><th>Product</th><th>Warehouse</th>")
                .append("<th>Required qty</th><th>Pick status</th><th>Batch</th></tr></thead><tbody>");
        for (OrderOpsDtos.PicklistLine line : picklist.lines()) {
            html.append("<tr><td>")
                    .append(escape(String.join(", ", line.orderReferences())))
                    .append("</td><td>")
                    .append(escape(line.sellerSkuCode()))
                    .append("</td><td>")
                    .append(escape(line.productName()))
                    .append("</td><td>")
                    .append(escape(picklist.warehouseName()))
                    .append("</td><td>")
                    .append(line.totalQuantity())
                    .append("</td><td>")
                    .append(escape(line.pickStatus()))
                    .append("</td><td>")
                    .append(escape(picklist.batchNumber()))
                    .append("</td></tr>");
        }
        html.append("</tbody></table></body></html>");
        return html.toString();
    }

    Optional<String> previewEnroll(UUID orderId, UUID batchId) {
        try {
            FulfillmentBatch batch = require(batchId);
            if (batch.getStatus() != BatchStatus.OPEN) {
                return Optional.of("Batch is not OPEN");
            }
            OrderDtos.OrderResponse order = orderService.get(orderId);
            if (order.status() == OrderStatus.CANCELLED) {
                return Optional.of("Cancelled orders cannot join a batch");
            }
            List<OrderItem> lines =
                    items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, TenantContext.tenantId());
            for (OrderItem line : lines) {
                if (!line.getWarehouseId().equals(batch.getWarehouseId())) {
                    return Optional.of("Order warehouse does not match batch warehouse");
                }
            }
            if (!members.findActiveMemberships(TenantContext.tenantId(), orderId).isEmpty()) {
                return Optional.of("Order is already in an active batch");
            }
            return Optional.empty();
        } catch (ApiException ex) {
            return Optional.of(ex.getMessage());
        }
    }

    Map<UUID, Membership> activeMemberships(List<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Membership> map = new LinkedHashMap<>();
        for (FulfillmentBatchOrder member :
                members.findActiveMembershipsForOrders(TenantContext.tenantId(), orderIds)) {
            FulfillmentBatch batch = batches
                    .findByIdAndTenantId(member.getBatchId(), TenantContext.tenantId())
                    .orElse(null);
            if (batch != null) {
                map.put(member.getOrderId(), new Membership(batch.getId(), batch.getBatchNumber()));
            }
        }
        return map;
    }

    private FulfillmentBatch require(UUID id) {
        return batches
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Batch not found"));
    }

    private String nextBatchNumber(UUID tenantId) {
        for (int i = 0; i < 5; i++) {
            String candidate = "BAT-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase()
                    + "-" + Integer.toString((int) (Math.random() * 0xFFF), 36).toUpperCase();
            if (!batches.existsByTenantIdAndBatchNumber(tenantId, candidate)) {
                return candidate;
            }
        }
        throw new ApiException(500, "Could not allocate a batch number");
    }

    private String warehouseName(UUID warehouseId) {
        try {
            return warehouses.get(warehouseId).name();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private OrderOpsDtos.BatchResponse toResponse(FulfillmentBatch batch, String warehouseName, int orderCount) {
        return new OrderOpsDtos.BatchResponse(
                batch.getId(),
                batch.getBatchNumber(),
                batch.getWarehouseId(),
                warehouseName,
                batch.getStatus(),
                batch.getCreatedByUserId(),
                orderCount,
                batch.getCreatedAt(),
                batch.getUpdatedAt(),
                batch.getCompletedAt());
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public record Membership(UUID batchId, String batchNumber) {
    }

    private static final class Agg {
        private final UUID skuId;
        private final String sellerSkuCode;
        private final String productName;
        private int qty;
        private final Set<String> orderRefs = new LinkedHashSet<>();

        private Agg(UUID skuId, String sellerSkuCode, String productName) {
            this.skuId = skuId;
            this.sellerSkuCode = sellerSkuCode;
            this.productName = productName;
        }
    }
}
