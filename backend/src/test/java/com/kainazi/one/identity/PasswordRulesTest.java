package com.kainazi.one.identity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordRulesTest {

    @Test
    void acceptsAsciiPasswordsAtBoundary() {
        assertTrue(PasswordRules.isAcceptable("password"));
        assertTrue(PasswordRules.isAcceptable("a".repeat(72)));
        assertTrue(PasswordRules.isAcceptable("a".repeat(8)));
    }

    @Test
    void rejectsAsciiPasswordsExceedingByteLimit() {
        assertFalse(PasswordRules.isAcceptable("a".repeat(73)));
    }

    @Test
    void acceptsMultibyteWithinByteLimit() {
        // "パスワード12" is 8 chars but more than 8 UTF-8 bytes; still under 72.
        assertTrue(PasswordRules.isAcceptable("パスワード12"));
        // 24 × U+3042 (あ, 3 bytes) = 72 bytes
        assertTrue(PasswordRules.isAcceptable("あ".repeat(24)));
    }

    @Test
    void rejectsMultibyteExceedingByteLimitDespiteFewerThan72Characters() {
        // 25 × あ = 75 bytes, 25 characters
        assertFalse(PasswordRules.isAcceptable("あ".repeat(25)));
    }

    @Test
    void rejectsShortBlankAndNull() {
        assertFalse(PasswordRules.isAcceptable(null));
        assertFalse(PasswordRules.isAcceptable("short"));
        assertFalse(PasswordRules.isAcceptable("        "));
    }
}
