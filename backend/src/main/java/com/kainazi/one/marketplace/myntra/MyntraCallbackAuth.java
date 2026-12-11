package com.kainazi.one.marketplace.myntra;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Callback authentication: if a callbackApiKey is configured the {@code x-api-key} header must match it.
 * If none is configured, MOCKIFY connections accept the callback while PRODUCTION connections refuse it
 * (an open production callback endpoint is never acceptable).
 */
public final class MyntraCallbackAuth {

    public static final String HEADER = "x-api-key";

    private MyntraCallbackAuth() {
    }

    public static boolean isAuthorized(MyntraCredentials credentials, String presentedKey) {
        String expected = credentials.callbackApiKey();
        if (expected == null || expected.isBlank()) {
            return !credentials.isProduction();
        }
        if (presentedKey == null) {
            return false;
        }
        // Compare digests so length differences do not short-circuit the comparison.
        return MessageDigest.isEqual(sha256(expected), sha256(presentedKey));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
