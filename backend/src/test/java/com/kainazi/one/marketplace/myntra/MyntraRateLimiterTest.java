package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class MyntraRateLimiterTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void defaultIsOneHundredRequestsPerMinute() {
        assertThat(new MyntraProperties().getRateLimitPerMinute()).isEqualTo(100);
    }

    @Test
    void allowsConfiguredBurstThenQueuesUntilTheWindowFrees() {
        MyntraProperties properties = new MyntraProperties();
        properties.setRateLimitPerMinute(100);
        AtomicLong now = new AtomicLong(1_000 * SECOND);
        MyntraRateLimiter limiter = new MyntraRateLimiter(properties, now::get);

        for (int i = 0; i < 100; i++) {
            assertThat(limiter.reserve("c1")).as("request %d", i + 1).isZero();
        }
        // 101st must wait until the first slot (t=0) leaves the 60s window.
        assertThat(limiter.reserve("c1")).isEqualTo(60 * SECOND);

        now.addAndGet(30 * SECOND);
        // another queued request: its gate is the second slot, also 60s after t=0 -> 30s from now
        assertThat(limiter.reserve("c1")).isEqualTo(30 * SECOND);

        now.addAndGet(31 * SECOND); // t=61s: original 100 slots expired; only the two queued slots remain
        assertThat(limiter.reserve("c1")).isZero();
    }

    @Test
    void windowsAreIndependentPerKey() {
        MyntraProperties properties = new MyntraProperties();
        properties.setRateLimitPerMinute(2);
        MyntraRateLimiter limiter = new MyntraRateLimiter(properties, () -> 5 * SECOND);

        assertThat(limiter.reserve("tenant-a")).isZero();
        assertThat(limiter.reserve("tenant-a")).isZero();
        assertThat(limiter.reserve("tenant-a")).isPositive();
        assertThat(limiter.reserve("tenant-b")).isZero();
    }

    @Test
    void slotsExpireAfterOneMinute() {
        MyntraProperties properties = new MyntraProperties();
        properties.setRateLimitPerMinute(1);
        AtomicLong now = new AtomicLong(10 * SECOND);
        MyntraRateLimiter limiter = new MyntraRateLimiter(properties, now::get);

        assertThat(limiter.reserve("k")).isZero();
        now.addAndGet(59 * SECOND);
        assertThat(limiter.reserve("k")).isEqualTo(1 * SECOND);
        now.addAndGet(120 * SECOND);
        assertThat(limiter.reserve("k")).isZero();
    }

    @Test
    void transportFailsFastWithRetryable429WhenWaitExceedsMaximum() {
        MyntraProperties properties = new MyntraProperties();
        properties.setRateLimitPerMinute(1);
        properties.setRateLimitMaxWait(Duration.ofMillis(10));
        MyntraRateLimiter limiter = new MyntraRateLimiter(properties, () -> 0L);
        limiter.reserve("c1"); // consume the only slot
        MyntraHttpTransport transport = new MyntraHttpTransport(properties, limiter);
        MyntraRequest request = new MyntraRequest(
                "GET", java.net.URI.create("http://127.0.0.1:1/never-called"), java.util.Map.of(), null);

        assertThatThrownBy(() -> transport.send("c1", request))
                .isInstanceOf(MyntraException.class)
                .hasMessageStartingWith(MyntraException.RATE_LIMITED)
                .satisfies(ex -> {
                    assertThat(((MyntraException) ex).getStatus()).isEqualTo(429);
                    assertThat(((MyntraException) ex).isRetryable()).isTrue();
                });
    }
}
