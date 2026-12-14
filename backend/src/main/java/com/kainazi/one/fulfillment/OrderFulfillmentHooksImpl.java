package com.kainazi.one.fulfillment;

import com.kainazi.one.order.OrderFulfillmentHooks;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OrderFulfillmentHooksImpl implements OrderFulfillmentHooks {

    private final FulfillmentRepository fulfillments;
    private final FulfillmentItemRepository items;
    private final FulfillmentStatusHistoryRepository history;

    public OrderFulfillmentHooksImpl(
            FulfillmentRepository fulfillments,
            FulfillmentItemRepository items,
            FulfillmentStatusHistoryRepository history) {
        this.fulfillments = fulfillments;
        this.items = items;
        this.history = history;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasDispatchedQuantity(UUID orderId) {
        return items.sumDispatchedForOrder(TenantContext.tenantId(), orderId) > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasNonCancelledFulfillment(UUID orderId) {
        return fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(TenantContext.tenantId(), orderId).stream()
                .anyMatch(f -> f.getStatus() != FulfillmentStatus.CANCELLED);
    }

    @Override
    @Transactional
    public void cancelOpenForOrder(UUID orderId, String reason) {
        UUID tenantId = TenantContext.tenantId();
        List<Fulfillment> open = fulfillments.findByTenantIdAndOrderIdOrderByCreatedAtAsc(tenantId, orderId);
        Instant now = Instant.now();
        for (Fulfillment fulfillment : open) {
            if (fulfillment.getStatus() == FulfillmentStatus.CANCELLED
                    || fulfillment.getStatus() == FulfillmentStatus.DISPATCHED) {
                // Terminal: keep shipment/dispatch history; do not reverse inventory.
                continue;
            }
            List<FulfillmentItem> fulfillmentItems =
                    items.findByFulfillmentIdAndTenantIdOrderByCreatedAtAsc(fulfillment.getId(), tenantId);
            boolean anyDispatched = fulfillmentItems.stream().anyMatch(item -> item.getDispatchedQuantity() > 0);
            if (anyDispatched) {
                // Cancelling would exclude dispatched qty from aggregates; reject instead.
                throw new ApiException(
                        409,
                        "Order has in-progress fulfillment with dispatched quantities and cannot be cancelled");
            }
            FulfillmentStatus previous = fulfillment.getStatus();
            fulfillment.transitionTo(FulfillmentStatus.CANCELLED, now);
            fulfillments.save(fulfillment);
            history.save(new FulfillmentStatusHistory(
                    UUID.randomUUID(),
                    tenantId,
                    fulfillment.getId(),
                    previous,
                    FulfillmentStatus.CANCELLED,
                    reason,
                    TenantContext.userId(),
                    now));
        }
    }
}
