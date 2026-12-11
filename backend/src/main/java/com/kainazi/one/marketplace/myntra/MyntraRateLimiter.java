package com.kainazi.one.marketplace.myntra;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Sliding-window limiter, one window per key (connection). Each call reserves a slot and returns how long the
 * caller must wait before sending; slots are never handed out beyond {@code limit} per {@code window}.
 */
@Component
public class MyntraRateLimiter {

    private static final long WINDOW_NANOS = 60_000_000_000L;

    private final MyntraProperties properties;
    private final LongSupplier nanoTime;
    private final ConcurrentMap<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    @Autowired
    public MyntraRateLimiter(MyntraProperties properties) {
        this(properties, System::nanoTime);
    }

    public MyntraRateLimiter(MyntraProperties properties, LongSupplier nanoTime) {
        this.properties = properties;
        this.nanoTime = nanoTime;
    }

    /** Reserves a slot and returns the nanoseconds to wait (0 = send now). */
    public long reserve(String key) {
        int limit = Math.max(1, properties.getRateLimitPerMinute());
        Deque<Long> window = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (window) {
            long now = nanoTime.getAsLong();
            while (!window.isEmpty() && window.peekFirst() <= now - WINDOW_NANOS) {
                window.pollFirst();
            }
            long slot = now;
            if (window.size() >= limit) {
                // The (size-limit+1)-th oldest slot frees up first; slots are monotonically increasing.
                long gate = oldestBlocking(window, limit);
                slot = Math.max(now, gate + WINDOW_NANOS);
            }
            window.addLast(slot);
            return Math.max(0L, slot - now);
        }
    }

    private static long oldestBlocking(Deque<Long> window, int limit) {
        int skip = window.size() - limit;
        int index = 0;
        for (Long slot : window) {
            if (index == skip) {
                return slot;
            }
            index++;
        }
        return window.peekFirst();
    }

    /** Releases a reservation made by {@link #reserve(String)} that was abandoned without sending. */
    public void cancelLast(String key) {
        Deque<Long> window = windows.get(key);
        if (window != null) {
            synchronized (window) {
                window.pollLast();
            }
        }
    }
}
