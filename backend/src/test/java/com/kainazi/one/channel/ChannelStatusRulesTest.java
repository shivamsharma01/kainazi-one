package com.kainazi.one.channel;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.web.ApiException;
import org.junit.jupiter.api.Test;

class ChannelStatusRulesTest {

    @Test
    void acceptsActivateAndDeactivateStatuses() {
        assertDoesNotThrow(() -> ChannelStatusRules.requireAdministrativeStatus(ChannelConnectionStatus.ACTIVE));
        assertDoesNotThrow(() -> ChannelStatusRules.requireAdministrativeStatus(ChannelConnectionStatus.INACTIVE));
    }

    @Test
    void rejectsPendingAndErrorAsRequestedStatuses() {
        ApiException pending = assertThrows(
                ApiException.class,
                () -> ChannelStatusRules.requireAdministrativeStatus(ChannelConnectionStatus.PENDING));
        ApiException error = assertThrows(
                ApiException.class,
                () -> ChannelStatusRules.requireAdministrativeStatus(ChannelConnectionStatus.ERROR));
        assertEquals(400, pending.getStatus());
        assertEquals(400, error.getStatus());
    }
}
