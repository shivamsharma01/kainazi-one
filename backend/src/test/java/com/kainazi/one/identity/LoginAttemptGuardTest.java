package com.kainazi.one.identity;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.web.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginAttemptGuardTest {

    @Test
    void blocksAfterConfiguredFailuresAndRecoversAfterWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        AuthProperties properties = new AuthProperties(false, 3, Duration.ofMinutes(15), 1000, Duration.ofSeconds(2));
        LoginAttemptGuard guard = LoginAttemptGuard.forTests(properties, clock);

        String email = "owner@example.com";
        guard.recordFailure(email);
        guard.recordFailure(email);
        assertDoesNotThrow(() -> guard.assertAllowed(email));
        guard.recordFailure(email);

        ApiException blocked = assertThrows(ApiException.class, () -> guard.assertAllowed(email));
        assertEquals(429, blocked.getStatus());

        clock.advance(Duration.ofMinutes(15).plusSeconds(1));
        assertDoesNotThrow(() -> guard.assertAllowed(email));
    }

    @Test
    void successfulClearAllowsImmediateRetry() {
        AuthProperties properties = new AuthProperties(false, 2, Duration.ofMinutes(15), 1000, Duration.ofSeconds(2));
        LoginAttemptGuard guard = LoginAttemptGuard.forTests(properties, Clock.systemUTC());
        String email = "member@example.com";
        guard.recordFailure(email);
        guard.recordFailure(email);
        assertThrows(ApiException.class, () -> guard.assertAllowed(email));
        guard.clear(email);
        assertDoesNotThrow(() -> guard.assertAllowed(email));
    }

    @Test
    void capsTrackedKeys() {
        AuthProperties properties = new AuthProperties(false, 5, Duration.ofMinutes(15), 100, Duration.ofSeconds(2));
        LoginAttemptGuard guard = LoginAttemptGuard.forTests(properties, Clock.systemUTC());
        for (int i = 0; i < 150; i++) {
            guard.recordFailure("user-" + i + "@example.com");
        }
        assertEquals(100, guard.trackedKeys());
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
