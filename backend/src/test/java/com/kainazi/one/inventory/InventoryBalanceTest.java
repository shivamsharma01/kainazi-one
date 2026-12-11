package com.kainazi.one.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryBalanceTest {

    @Test
    void calculatesAvailableQuantity() {
        InventoryBalance balance = balance(10, 3);
        assertEquals(7, balance.getAvailableQuantity());
    }

    @Test
    void rejectsNegativeOnHand() {
        InventoryBalance balance = balance(2, 0);
        assertThrows(IllegalArgumentException.class, () -> balance.applyOnHandDelta(-3, Instant.now()));
    }

    @Test
    void rejectsOnHandBelowReserved() {
        InventoryBalance balance = balance(5, 3);
        assertThrows(IllegalArgumentException.class, () -> balance.applyOnHandDelta(-3, Instant.now()));
    }

    @Test
    void rejectsReservedAboveOnHand() {
        InventoryBalance balance = balance(5, 2);
        assertThrows(IllegalArgumentException.class, () -> balance.applyReservedDelta(4, Instant.now()));
    }

    private InventoryBalance balance(int onHand, int reserved) {
        Instant now = Instant.now();
        return new InventoryBalance(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), onHand, reserved, now, now);
    }
}
