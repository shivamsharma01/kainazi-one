package com.kainazi.one.returns;

/** Pure quantity rules shared by the service and unit tests. */
public final class ReturnQuantities {

    private ReturnQuantities() {
    }

    /** Eligible = dispatched minus quantities already requested on active (non rejected/cancelled) returns. */
    public static int eligible(int dispatched, int alreadyRequested) {
        return Math.max(0, dispatched - alreadyRequested);
    }

    public static boolean canInspect(int received, int accepted, int rejected) {
        return accepted >= 0 && rejected >= 0 && accepted + rejected <= received;
    }

    public static boolean isFullyInspected(int received, int accepted, int rejected) {
        return accepted + rejected == received;
    }
}
