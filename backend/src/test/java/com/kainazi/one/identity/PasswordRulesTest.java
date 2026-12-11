package com.kainazi.one.identity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordRulesTest {

    @Test
    void acceptsPasswordsWithinLengthBounds() {
        assertTrue(PasswordRules.isAcceptable("password"));
        assertTrue(PasswordRules.isAcceptable("a".repeat(72)));
    }

    @Test
    void rejectsShortBlankAndOverlongPasswords() {
        assertFalse(PasswordRules.isAcceptable(null));
        assertFalse(PasswordRules.isAcceptable("short"));
        assertFalse(PasswordRules.isAcceptable("        "));
        assertFalse(PasswordRules.isAcceptable("a".repeat(73)));
    }
}
