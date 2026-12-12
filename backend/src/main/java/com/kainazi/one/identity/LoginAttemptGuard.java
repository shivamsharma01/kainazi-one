package com.kainazi.one.identity;

import com.kainazi.one.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Bounds failed login attempts per normalized email hash.
 *
 * <p>Keys are SHA-256 of the email (never the password). The map is capped so memory cannot grow
 * without bound. This is a single-instance interim control: each app node has its own counters.
 */
@Component
public class LoginAttemptGuard {

    private final AuthProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptGuard(AuthProperties properties) {
        this.properties = properties;
        this.clock = Clock.systemUTC();
    }

    static LoginAttemptGuard forTests(AuthProperties properties, Clock clock) {
        return new LoginAttemptGuard(properties, clock);
    }

    private LoginAttemptGuard(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void assertAllowed(String normalizedEmail) {
        String key = keyFor(normalizedEmail);
        Window window = attempts.get(key);
        if (window == null) {
            return;
        }
        Instant now = clock.instant();
        if (window.expired(now, properties.loginFailureWindow())) {
            attempts.remove(key, window);
            return;
        }
        if (window.failures.get() >= properties.loginMaxFailures()) {
            throw new ApiException(429, "Too many failed login attempts; try again later");
        }
    }

    public void recordFailure(String normalizedEmail) {
        String key = keyFor(normalizedEmail);
        Instant now = clock.instant();
        attempts.compute(key, (ignored, existing) -> {
            if (existing == null || existing.expired(now, properties.loginFailureWindow())) {
                return new Window(now, new AtomicInteger(1));
            }
            existing.failures.incrementAndGet();
            return existing;
        });
        trimIfNeeded();
    }

    public void clear(String normalizedEmail) {
        attempts.remove(keyFor(normalizedEmail));
    }

    int trackedKeys() {
        return attempts.size();
    }

    private void trimIfNeeded() {
        int max = properties.loginAttemptCacheMaxSize();
        if (attempts.size() <= max) {
            return;
        }
        Instant now = clock.instant();
        Iterator<Map.Entry<String, Window>> iterator = attempts.entrySet().iterator();
        while (iterator.hasNext() && attempts.size() > max) {
            Map.Entry<String, Window> entry = iterator.next();
            if (entry.getValue().expired(now, properties.loginFailureWindow())) {
                iterator.remove();
            }
        }
        iterator = attempts.entrySet().iterator();
        while (iterator.hasNext() && attempts.size() > max) {
            iterator.next();
            iterator.remove();
        }
    }

    static String keyFor(String normalizedEmail) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(normalizedEmail.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required", ex);
        }
    }

    private record Window(Instant startedAt, AtomicInteger failures) {
        boolean expired(Instant now, java.time.Duration window) {
            return !startedAt.plus(window).isAfter(now);
        }
    }
}
