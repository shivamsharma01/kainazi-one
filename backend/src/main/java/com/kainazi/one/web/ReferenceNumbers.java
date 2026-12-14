package com.kainazi.one.web;

import java.security.SecureRandom;
import java.util.function.Predicate;

/**
 * Allocates human-readable reference numbers: {@code PREFIX-<time36>-<rand36>}.
 * Uses {@link SecureRandom} and an existence check; callers must still rely on DB unique
 * constraints as the final collision guard.
 */
public final class ReferenceNumbers {

    private static final SecureRandom RANDOM = new SecureRandom();

    private ReferenceNumbers() {}

    /**
     * @param prefix short code such as ORD, FF, RET, BAT, SHP, PKG
     * @param randomMask exclusive upper bound for the random segment (e.g. 0xFFFF or 0xFFF)
     * @param alreadyUsed returns true when the candidate already exists for the tenant
     */
    public static String allocate(String prefix, int randomMask, Predicate<String> alreadyUsed) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("prefix is required");
        }
        if (randomMask < 1) {
            throw new IllegalArgumentException("randomMask must be positive");
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            String candidate = prefix
                    + "-"
                    + Long.toString(System.currentTimeMillis(), 36).toUpperCase()
                    + "-"
                    + Integer.toString(RANDOM.nextInt(randomMask), 36).toUpperCase();
            if (!alreadyUsed.test(candidate)) {
                return candidate;
            }
        }
        throw new ApiException(500, "Could not allocate a reference number");
    }
}
