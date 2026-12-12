package com.kainazi.one.inventory;

import java.util.Comparator;
import java.util.UUID;

/** Deterministic lock ordering for multi-item inventory operations: (skuId, warehouseId). */
public final class InventoryLockKeys {

    public static final Comparator<InventoryLockKey> ORDER =
            Comparator.comparing(InventoryLockKey::skuId).thenComparing(InventoryLockKey::warehouseId);

    private InventoryLockKeys() {
    }

    public record InventoryLockKey(UUID skuId, UUID warehouseId) {
        public InventoryLockKey {
            if (skuId == null || warehouseId == null) {
                throw new IllegalArgumentException("skuId and warehouseId are required");
            }
        }
    }

    public static InventoryLockKey of(UUID skuId, UUID warehouseId) {
        return new InventoryLockKey(skuId, warehouseId);
    }
}
