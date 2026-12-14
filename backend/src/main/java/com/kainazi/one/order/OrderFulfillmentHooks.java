package com.kainazi.one.order;

import java.util.UUID;

/**
 * Optional bridge from order lifecycle into fulfillment. Implemented by the fulfillment module;
 * unit tests may omit the bean.
 */
public interface OrderFulfillmentHooks {

    OrderFulfillmentHooks NOOP = new OrderFulfillmentHooks() {};

    /** True when any non-cancelled fulfillment has dispatched quantity for the order. */
    default boolean hasDispatchedQuantity(UUID orderId) {
        return false;
    }

    default boolean hasNonCancelledFulfillment(UUID orderId) {
        return false;
    }

    /** Cancels all non-terminal fulfillments for the order. Dispatched fulfillments are left intact. */
    default void cancelOpenForOrder(UUID orderId, String reason) {
    }
}
