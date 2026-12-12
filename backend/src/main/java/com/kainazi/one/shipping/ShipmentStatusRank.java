package com.kainazi.one.shipping;

/**
 * Monotonic ranks for derived shipment logistics status.
 *
 * <p>Raw tracking events are always retained; only the derived {@code shipments.status} is gated.
 * Missing/unreliable provider timestamps do not affect ranking — status rank and event identity do.
 * CANCELLED and DELIVERED are terminal for advancement from stale lower-rank events.
 */
public final class ShipmentStatusRank {

    private ShipmentStatusRank() {}

    public static int ofLogistics(String status) {
        if (status == null || status.isBlank()) {
            return 0;
        }
        return switch (status.trim().toUpperCase()) {
            case "DISPATCHED" -> 5;
            case "BOOKED" -> 10;
            case "PICKED_UP" -> 20;
            case "IN_TRANSIT" -> 30;
            case "OUT_FOR_DELIVERY" -> 40;
            case "DELIVERY_FAILED" -> 45;
            case "RETURN_TO_ORIGIN" -> 50;
            case "DELIVERED" -> 100;
            case "CANCELLED" -> 90;
            default -> 0;
        };
    }

    public static int ofTracking(TrackingStatus status) {
        if (status == null) {
            return 0;
        }
        return switch (status) {
            case LABEL_CREATED, BOOKED -> 10;
            case PICKED_UP -> 20;
            case IN_TRANSIT -> 30;
            case OUT_FOR_DELIVERY -> 40;
            case DELIVERY_FAILED -> 45;
            case RETURN_TO_ORIGIN -> 50;
            case DELIVERED -> 100;
            case CANCELLED -> 90;
            case UNKNOWN -> 0;
        };
    }

    public static boolean mayAdvance(String currentLogistics, TrackingStatus incoming) {
        if (incoming == null || incoming == TrackingStatus.UNKNOWN) {
            return false;
        }
        int current = ofLogistics(currentLogistics);
        int next = ofTracking(incoming);
        // Terminal: do not reopen CANCELLED/DELIVERED with a lower-or-equal non-matching status.
        if ("DELIVERED".equalsIgnoreCase(currentLogistics) && incoming != TrackingStatus.DELIVERED) {
            return false;
        }
        if ("CANCELLED".equalsIgnoreCase(currentLogistics) && incoming != TrackingStatus.CANCELLED) {
            return false;
        }
        return next >= current;
    }
}
