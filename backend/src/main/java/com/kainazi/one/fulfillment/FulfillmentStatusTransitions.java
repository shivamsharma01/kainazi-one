package com.kainazi.one.fulfillment;

import com.kainazi.one.web.ApiException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class FulfillmentStatusTransitions {

    private static final Map<FulfillmentStatus, Set<FulfillmentStatus>> ALLOWED = new EnumMap<>(FulfillmentStatus.class);

    static {
        ALLOWED.put(FulfillmentStatus.CREATED, EnumSet.of(FulfillmentStatus.PICKING, FulfillmentStatus.CANCELLED));
        ALLOWED.put(
                FulfillmentStatus.PICKING,
                EnumSet.of(FulfillmentStatus.PICKED, FulfillmentStatus.PICKING, FulfillmentStatus.CANCELLED));
        ALLOWED.put(
                FulfillmentStatus.PICKED,
                EnumSet.of(FulfillmentStatus.PACKING, FulfillmentStatus.CANCELLED));
        ALLOWED.put(
                FulfillmentStatus.PACKING,
                EnumSet.of(FulfillmentStatus.PACKED, FulfillmentStatus.PACKING, FulfillmentStatus.CANCELLED));
        ALLOWED.put(
                FulfillmentStatus.PACKED,
                EnumSet.of(FulfillmentStatus.DISPATCHED, FulfillmentStatus.PACKED, FulfillmentStatus.CANCELLED));
        ALLOWED.put(FulfillmentStatus.DISPATCHED, EnumSet.noneOf(FulfillmentStatus.class));
        ALLOWED.put(FulfillmentStatus.CANCELLED, EnumSet.noneOf(FulfillmentStatus.class));
    }

    private FulfillmentStatusTransitions() {
    }

    public static void requireAllowed(FulfillmentStatus from, FulfillmentStatus to) {
        if (from == to
                && (from == FulfillmentStatus.PICKING
                        || from == FulfillmentStatus.PACKING
                        || from == FulfillmentStatus.PACKED)) {
            return;
        }
        Set<FulfillmentStatus> allowed = ALLOWED.getOrDefault(from, EnumSet.noneOf(FulfillmentStatus.class));
        if (!allowed.contains(to)) {
            throw new ApiException(409, "Cannot transition fulfillment from " + from + " to " + to);
        }
    }
}
