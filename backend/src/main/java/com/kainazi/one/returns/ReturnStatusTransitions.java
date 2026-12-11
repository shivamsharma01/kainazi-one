package com.kainazi.one.returns;

import com.kainazi.one.web.ApiException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class ReturnStatusTransitions {

    private static final Map<ReturnStatus, Set<ReturnStatus>> ALLOWED = new EnumMap<>(ReturnStatus.class);

    static {
        ALLOWED.put(
                ReturnStatus.REQUESTED,
                EnumSet.of(ReturnStatus.APPROVED, ReturnStatus.REJECTED, ReturnStatus.CANCELLED));
        ALLOWED.put(ReturnStatus.APPROVED, EnumSet.of(ReturnStatus.IN_TRANSIT, ReturnStatus.CANCELLED));
        ALLOWED.put(ReturnStatus.IN_TRANSIT, EnumSet.of(ReturnStatus.RECEIVED, ReturnStatus.CANCELLED));
        ALLOWED.put(ReturnStatus.RECEIVED, EnumSet.of(ReturnStatus.INSPECTING));
        ALLOWED.put(ReturnStatus.INSPECTING, EnumSet.of(ReturnStatus.COMPLETED, ReturnStatus.INSPECTING));
        ALLOWED.put(ReturnStatus.COMPLETED, EnumSet.noneOf(ReturnStatus.class));
        ALLOWED.put(ReturnStatus.REJECTED, EnumSet.noneOf(ReturnStatus.class));
        ALLOWED.put(ReturnStatus.CANCELLED, EnumSet.noneOf(ReturnStatus.class));
    }

    private ReturnStatusTransitions() {
    }

    public static boolean isAllowed(ReturnStatus from, ReturnStatus to) {
        return ALLOWED.getOrDefault(from, EnumSet.noneOf(ReturnStatus.class)).contains(to);
    }

    public static boolean isTerminal(ReturnStatus status) {
        return ALLOWED.getOrDefault(status, EnumSet.noneOf(ReturnStatus.class)).isEmpty();
    }

    public static void requireAllowed(ReturnStatus from, ReturnStatus to) {
        if (!isAllowed(from, to)) {
            throw new ApiException(409, "Cannot transition return from " + from + " to " + to);
        }
    }
}
