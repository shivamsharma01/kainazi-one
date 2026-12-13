package com.kainazi.one.identity;

import java.nio.charset.StandardCharsets;

/**
 * Password policy aligned with BCrypt's 72-byte input limit. Length is measured in UTF-8 bytes,
 * never silently truncated.
 */
public final class PasswordRules {

    public static final int MIN_UTF8_BYTES = 8;
    public static final int MAX_UTF8_BYTES = 72;

    private PasswordRules() {
    }

    public static boolean isAcceptable(String password) {
        if (password == null || password.isBlank()) {
            return false;
        }
        int bytes = password.getBytes(StandardCharsets.UTF_8).length;
        return bytes >= MIN_UTF8_BYTES && bytes <= MAX_UTF8_BYTES;
    }

    public static String validationMessage() {
        return "Password must be between "
                + MIN_UTF8_BYTES
                + " and "
                + MAX_UTF8_BYTES
                + " UTF-8 bytes";
    }
}
