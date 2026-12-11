package com.kainazi.one.returns;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.web.ApiException;
import org.junit.jupiter.api.Test;

class ReturnStatusTransitionsTest {

    @Test
    void allowsCustomerReturnHappyPath() {
        assertDoesNotThrow(() -> ReturnStatusTransitions.requireAllowed(ReturnStatus.REQUESTED, ReturnStatus.APPROVED));
        assertDoesNotThrow(() -> ReturnStatusTransitions.requireAllowed(ReturnStatus.APPROVED, ReturnStatus.IN_TRANSIT));
        assertDoesNotThrow(() -> ReturnStatusTransitions.requireAllowed(ReturnStatus.IN_TRANSIT, ReturnStatus.RECEIVED));
        assertDoesNotThrow(() -> ReturnStatusTransitions.requireAllowed(ReturnStatus.RECEIVED, ReturnStatus.INSPECTING));
        assertDoesNotThrow(() -> ReturnStatusTransitions.requireAllowed(ReturnStatus.INSPECTING, ReturnStatus.COMPLETED));
    }

    @Test
    void allowsRtoReceiveWithoutApproval() {
        assertDoesNotThrow(() -> ReturnStatusTransitions.requireAllowed(ReturnStatus.IN_TRANSIT, ReturnStatus.RECEIVED));
    }

    @Test
    void rejectsInvalidJumps() {
        assertThrows(
                ApiException.class,
                () -> ReturnStatusTransitions.requireAllowed(ReturnStatus.REQUESTED, ReturnStatus.COMPLETED));
        assertThrows(
                ApiException.class,
                () -> ReturnStatusTransitions.requireAllowed(ReturnStatus.COMPLETED, ReturnStatus.INSPECTING));
    }
}
