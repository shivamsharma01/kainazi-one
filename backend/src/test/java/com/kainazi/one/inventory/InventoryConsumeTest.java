package com.kainazi.one.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryConsumeTest {

    @Test
    void deductsOnHandAndReservedTogether() {
        Instant now = Instant.now();
        InventoryBalance balance = new InventoryBalance(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 10, 4, now, now);
        balance.applyOrderDeduction(2, now);
        assertEquals(8, balance.getOnHandQuantity());
        assertEquals(2, balance.getReservedQuantity());
        assertEquals(6, balance.getAvailableQuantity());
    }

    @Test
    void consumesReservationPartiallyThenFully() {
        Instant now = Instant.now();
        InventoryReservation reservation = new InventoryReservation(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "order-1",
                5,
                ReservationStatus.ACTIVE,
                now,
                now);
        reservation.consume(2, now);
        assertEquals(3, reservation.getQuantity());
        assertEquals(ReservationStatus.ACTIVE, reservation.getStatus());
        reservation.consume(3, now);
        assertEquals(0, reservation.getQuantity());
        assertEquals(ReservationStatus.CONSUMED, reservation.getStatus());
    }

    @Test
    void rejectsOverConsume() {
        Instant now = Instant.now();
        InventoryReservation reservation = new InventoryReservation(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "order-1",
                1,
                ReservationStatus.ACTIVE,
                now,
                now);
        assertThrows(IllegalArgumentException.class, () -> reservation.consume(2, now));
    }
}
