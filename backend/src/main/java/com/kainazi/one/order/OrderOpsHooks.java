package com.kainazi.one.order;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Collaborator hooks implemented by orderops. OrderService depends on an optional bean;
 * unit tests may pass a no-op.
 */
public interface OrderOpsHooks {

    OrderOpsHooks NOOP = new OrderOpsHooks() {};

    default void recordActivity(UUID orderId, String eventType, Map<String, String> metadata) {
    }

    default Map<UUID, OrderListExtras> enrichSummaries(List<UUID> orderIds) {
        return Map.of();
    }

    default void assignWarehouse(UUID orderId, UUID warehouseId) {
        throw new UnsupportedOperationException("Warehouse assignment requires orderops");
    }

    default void addToBatch(UUID orderId, UUID batchId) {
        throw new UnsupportedOperationException("Batch enrollment requires orderops");
    }

    default Optional<String> previewAssignWarehouse(UUID orderId, UUID warehouseId) {
        return Optional.of("Warehouse assignment requires orderops");
    }

    default Optional<String> previewAddToBatch(UUID orderId, UUID batchId) {
        return Optional.of("Batch enrollment requires orderops");
    }

    record OrderListExtras(
            UUID warehouseId,
            String warehouseName,
            String fulfillmentStatus,
            boolean exceptionOpen,
            UUID batchId,
            String batchNumber) {
    }
}
