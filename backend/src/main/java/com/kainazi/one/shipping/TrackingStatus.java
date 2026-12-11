package com.kainazi.one.shipping;

public enum TrackingStatus {
    LABEL_CREATED,
    BOOKED,
    PICKED_UP,
    IN_TRANSIT,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    RETURN_TO_ORIGIN,
    CANCELLED,
    UNKNOWN
}
