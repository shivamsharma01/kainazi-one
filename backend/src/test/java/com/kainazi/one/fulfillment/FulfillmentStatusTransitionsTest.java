package com.kainazi.one.fulfillment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.web.ApiException;
import org.junit.jupiter.api.Test;

class FulfillmentStatusTransitionsTest {

    @Test
    void allowsCoreWorkflow() {
        assertDoesNotThrow(() -> FulfillmentStatusTransitions.requireAllowed(FulfillmentStatus.CREATED, FulfillmentStatus.PICKING));
        assertDoesNotThrow(() -> FulfillmentStatusTransitions.requireAllowed(FulfillmentStatus.PICKING, FulfillmentStatus.PICKED));
        assertDoesNotThrow(() -> FulfillmentStatusTransitions.requireAllowed(FulfillmentStatus.PICKED, FulfillmentStatus.PACKING));
        assertDoesNotThrow(() -> FulfillmentStatusTransitions.requireAllowed(FulfillmentStatus.PACKING, FulfillmentStatus.PACKED));
        assertDoesNotThrow(() -> FulfillmentStatusTransitions.requireAllowed(FulfillmentStatus.PACKED, FulfillmentStatus.DISPATCHED));
    }

    @Test
    void rejectsInvalidJumps() {
        assertThrows(
                ApiException.class,
                () -> FulfillmentStatusTransitions.requireAllowed(FulfillmentStatus.CREATED, FulfillmentStatus.DISPATCHED));
    }
}
