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
        // Confirmed orders may be cancelled to release inventory reservations before fulfilment exists.
        ALLOWED.put(OrderStatus.CONFIRMED, EnumSet.of(OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    private OrderStatusTransitions() {
    }

    public static void requireAllowed(OrderStatus from, OrderStatus to) {
        Set<OrderStatus> allowed = ALLOWED.getOrDefault(from, EnumSet.noneOf(OrderStatus.class));
        if (!allowed.contains(to)) {
            throw new ApiException(409, "Cannot transition order from " + from + " to " + to);
        }
    }
}
