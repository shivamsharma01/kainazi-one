package com.kainazi.one.inventory;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Commits insert-if-absent for inventory balances in a short independent transaction so concurrent
 * first receipts do not hold uniqueness/gap locks across the caller's longer stock transaction.
 */
@Service
public class InventoryBalanceInitializer {

    private final InventoryBalanceRepository balances;

    public InventoryBalanceInitializer(InventoryBalanceRepository balances) {
        this.balances = balances;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureExists(UUID tenantId, UUID skuId, UUID warehouseId) {
        Instant now = Instant.now();
        balances.insertIgnoreBalance(
                UUID.randomUUID().toString(),
                tenantId.toString(),
                skuId.toString(),
                warehouseId.toString(),
                now,
                now);
    }
}
