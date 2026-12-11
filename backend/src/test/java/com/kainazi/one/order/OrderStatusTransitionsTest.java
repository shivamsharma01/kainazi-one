package com.kainazi.one.order;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.web.ApiException;
import org.junit.jupiter.api.Test;

class OrderStatusTransitionsTest {

    @Test
    void allowsDocumentedTransitions() {
        assertDoesNotThrow(() -> OrderStatusTransitions.requireAllowed(OrderStatus.NEW, OrderStatus.CONFIRMED));
        assertDoesNotThrow(() -> OrderStatusTransitions.requireAllowed(OrderStatus.NEW, OrderStatus.ON_HOLD));
        assertDoesNotThrow(() -> OrderStatusTransitions.requireAllowed(OrderStatus.ON_HOLD, OrderStatus.NEW));
        assertDoesNotThrow(() -> OrderStatusTransitions.requireAllowed(OrderStatus.ON_HOLD, OrderStatus.CANCELLED));
    }

    @Test
    void rejectsInvalidTransitions() {
        ApiException ex = assertThrows(
                ApiException.class,
                () -> OrderStatusTransitions.requireAllowed(OrderStatus.CONFIRMED, OrderStatus.ON_HOLD));
        assertEquals(409, ex.getStatus());
        assertDoesNotThrow(() -> OrderStatusTransitions.requireAllowed(OrderStatus.CONFIRMED, OrderStatus.CANCELLED));
        assertDoesNotThrow(() -> OrderStatusTransitions.requireAllowed(OrderStatus.CONFIRMED, OrderStatus.PROCESSING));
        assertThrows(
                ApiException.class,
                () -> OrderStatusTransitions.requireAllowed(OrderStatus.CANCELLED, OrderStatus.NEW));
    }
}
