package com.kainazi.one.orderops;

import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.fulfillment.FulfillmentStatus;
import com.kainazi.one.marketplace.MarketplaceSyncService;
import com.kainazi.one.marketplace.SyncStatus;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.order.OrderStatus;
import com.kainazi.one.returns.ReturnService;
import com.kainazi.one.returns.ReturnStatus;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thin operational work queues backed by persisted counts. Does not invent SLA priorities.
 */
@Service
public class OperationalQueueService {

    private final OrderService orders;
    private final FulfillmentService fulfillments;
    private final OrderExceptionRepository exceptions;
    private final ReturnService returns;
    private final MarketplaceSyncService syncOps;

    public OperationalQueueService(
            OrderService orders,
            FulfillmentService fulfillments,
            OrderExceptionRepository exceptions,
            ReturnService returns,
            MarketplaceSyncService syncOps) {
        this.orders = orders;
        this.fulfillments = fulfillments;
        this.exceptions = exceptions;
        this.returns = returns;
        this.syncOps = syncOps;
    }

    @Transactional(readOnly = true)
    public OrderOpsDtos.WorkQueuesResponse queues() {
        List<OrderOpsDtos.WorkQueueItem> items = new ArrayList<>();

        long awaitingProcessing = orders.countByStatuses(EnumSet.of(OrderStatus.NEW, OrderStatus.CONFIRMED));
        items.add(queue(
                "orders_awaiting_processing",
                "Orders awaiting processing",
                awaitingProcessing,
                "/orders?status=NEW",
                "Confirm or move eligible orders into processing"));

        long onHold = orders.countByStatus(OrderStatus.ON_HOLD);
        items.add(queue(
                "orders_on_hold",
                "Orders on hold",
                onHold,
                "/orders?status=ON_HOLD",
                "Review hold reason and release when ready"));

        long picking = fulfillments.countByStatuses(EnumSet.of(
                FulfillmentStatus.CREATED,
                FulfillmentStatus.PICKING,
                FulfillmentStatus.PICKED,
                FulfillmentStatus.PACKING));
        items.add(queue(
                "fulfillments_in_progress",
                "Picking / packing in progress",
                picking,
                "/fulfillment",
                "Continue pick, pack, or complete short picks"));

        long readyDispatch = fulfillments.countByStatuses(EnumSet.of(FulfillmentStatus.PACKED));
        items.add(queue(
                "fulfillments_ready_dispatch",
                "Ready for dispatch",
                readyDispatch,
                "/fulfillment?status=PACKED",
                "Dispatch packed packages"));

        long booking = fulfillments.countShipmentsByBookingStatuses(List.of("NOT_BOOKED", "FAILED", "PENDING"));
        items.add(queue(
                "shipments_awaiting_booking",
                "Shipments awaiting booking",
                booking,
                "/shipping",
                "Book courier or enter manual AWB"));

        long openExceptions = exceptions.countByTenantIdAndStatus(
                com.kainazi.one.tenancy.TenantContext.tenantId(), ExceptionStatus.OPEN);
        items.add(queue(
                "open_exceptions",
                "Open operational exceptions",
                openExceptions,
                "/order-ops/exceptions?status=OPEN",
                "Investigate and resolve"));

        long returnsOpen = returns.countByStatuses(EnumSet.of(
                ReturnStatus.REQUESTED,
                ReturnStatus.APPROVED,
                ReturnStatus.IN_TRANSIT,
                ReturnStatus.RECEIVED,
                ReturnStatus.INSPECTING));
        items.add(queue(
                "returns_awaiting",
                "Returns awaiting inspection or completion",
                returnsOpen,
                "/returns",
                "Receive, inspect, or complete return"));

        long syncFailed = syncOps.countByStatuses(EnumSet.of(SyncStatus.FAILED, SyncStatus.RETRY_SCHEDULED));
        items.add(queue(
                "marketplace_ops_attention",
                "Marketplace operations needing attention",
                syncFailed,
                "/marketplace",
                "Review failed or retry-scheduled sync operations"));

        return new OrderOpsDtos.WorkQueuesResponse(items);
    }

    private static OrderOpsDtos.WorkQueueItem queue(
            String key, String label, long count, String href, String nextAction) {
        return new OrderOpsDtos.WorkQueueItem(key, label, count, href, nextAction);
    }
}
