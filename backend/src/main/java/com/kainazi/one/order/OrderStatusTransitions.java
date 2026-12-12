package com.kainazi.one.order;

import com.kainazi.one.web.ApiException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class OrderStatusTransitions {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED.put(OrderStatus.NEW, EnumSet.of(OrderStatus.ON_HOLD, OrderStatus.CONFIRMED, OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.ON_HOLD, EnumSet.of(OrderStatus.NEW, OrderStatus.CONFIRMED, OrderStatus.CANCELLED));
        ALLOWED.put(
                OrderStatus.CONFIRMED,
                EnumSet.of(OrderStatus.PROCESSING, OrderStatus.CANCELLED));
        ALLOWED.put(
                OrderStatus.PROCESSING,
                EnumSet.of(OrderStatus.PARTIALLY_FULFILLED, OrderStatus.FULFILLED, OrderStatus.CANCELLED));
        ALLOWED.put(
                OrderStatus.PARTIALLY_FULFILLED,
                EnumSet.of(OrderStatus.FULFILLED, OrderStatus.CANCELLED, OrderStatus.PARTIALLY_FULFILLED));
        ALLOWED.put(OrderStatus.FULFILLED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    private OrderStatusTransitions() {
    }

    public static void requireAllowed(OrderStatus from, OrderStatus to) {
        if (from == to && from == OrderStatus.PARTIALLY_FULFILLED) {
            return;
        }
        Set<OrderStatus> allowed = ALLOWED.getOrDefault(from, EnumSet.noneOf(OrderStatus.class));
        if (!allowed.contains(to)) {
            throw new ApiException(409, "Cannot transition order from " + from + " to " + to);
        }
    }

    public static boolean canCreateFulfillment(OrderStatus status) {
        return status == OrderStatus.CONFIRMED
                || status == OrderStatus.PROCESSING
                || status == OrderStatus.PARTIALLY_FULFILLED;
    }

    public static boolean releasesReservationsOnCancel(OrderStatus status) {
        return status == OrderStatus.CONFIRMED
                || status == OrderStatus.PROCESSING
                || status == OrderStatus.PARTIALLY_FULFILLED;
    }

    public static boolean canConfirm(OrderStatus status) {
        return ALLOWED.getOrDefault(status, EnumSet.noneOf(OrderStatus.class)).contains(OrderStatus.CONFIRMED);
    }

    public static boolean canCancel(OrderStatus status) {
        return ALLOWED.getOrDefault(status, EnumSet.noneOf(OrderStatus.class)).contains(OrderStatus.CANCELLED);
    }
}
