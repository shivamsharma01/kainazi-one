package com.kainazi.one.order;

import java.util.Map;
import java.util.UUID;

/**
 * Optional collaborator for operational timeline events. Implemented by orderops.
 * OrderService must remain usable when no implementation is present (unit tests).
 */
public interface OrderActivityRecorder {

    void record(UUID orderId, String eventType, Map<String, String> metadata);
}
