package com.kainazi.one.web;

/** Shared blank/trim normalization for request strings. */
public final class TextInputs {

    private TextInputs() {}

    public static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String requireText(String value, String message) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            throw new ApiException(400, message);
        }
        return normalized;
    }
}
