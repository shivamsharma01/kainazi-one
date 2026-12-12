package com.kainazi.one.shipping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class CredentialCipherTest {

    @Test
    void encryptsAndDecryptsRoundTripWithoutStoringPlaintext() {
        CredentialCipher cipher = new CredentialCipher("unit-test-shipping-secret-key-32b!");
        String plaintext = "{\"apiKey\":\"abc-123\"}";
        String encrypted = cipher.encrypt(plaintext);
        assertNotEquals(plaintext, encrypted);
        assertEquals(plaintext, cipher.decrypt(encrypted));
        assertNull(cipher.encrypt(null));
        assertNull(cipher.decrypt(null));
    }
}
