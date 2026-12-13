package com.kainazi.one.shipping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kainazi.one.web.ApiException;
import org.junit.jupiter.api.Test;

class CredentialCipherTest {

    private static final String KEY_A = "unit-test-shipping-secret-key-32b!";
    private static final String KEY_B = "unit-test-rotated-secret-key-32bb!";

    @Test
    void encryptsAndDecryptsRoundTripWithoutStoringPlaintext() {
        CredentialCipher cipher = CredentialCipher.forTest(KEY_A);
        String plaintext = "{\"apiKey\":\"abc-123\"}";
        String encrypted = cipher.encrypt(plaintext);
        assertThat(encrypted).isNotEqualTo(plaintext).startsWith("v1:k0:");
        assertThat(cipher.decrypt(encrypted)).isEqualTo(plaintext);
        assertThat(cipher.encrypt(null)).isNull();
        assertThat(cipher.decrypt(null)).isNull();
    }

    @Test
    void newEncryptionUsesActiveKeyId() {
        CredentialCipher cipher = CredentialCipher.forTest(KEY_B, "k1", KEY_A, "k0");
        String encrypted = cipher.encrypt("secret-value");
        assertThat(encrypted).startsWith("v1:k1:");
        assertThat(cipher.decrypt(encrypted)).isEqualTo("secret-value");
    }

    @Test
    void decryptsLegacyCiphertextWithActiveKey() {
        CredentialCipher writer = CredentialCipher.forTest(KEY_A);
        String legacy = writer.encryptLegacyUnversioned("{\"token\":\"legacy\"}");
        assertThat(legacy).doesNotStartWith("v1:");
        assertThat(writer.decrypt(legacy)).isEqualTo("{\"token\":\"legacy\"}");
    }

    @Test
    void decryptsLegacyCiphertextWithPreviousKeyDuringRotation() {
        CredentialCipher oldCipher = CredentialCipher.forTest(KEY_A);
        String legacy = oldCipher.encryptLegacyUnversioned("marketplace-secret");

        CredentialCipher rotated = CredentialCipher.forTest(KEY_B, "k1", KEY_A, "k0");
        assertThat(rotated.decrypt(legacy)).isEqualTo("marketplace-secret");
    }

    @Test
    void decryptsVersionedPreviousKeyCiphertext() {
        CredentialCipher oldCipher = CredentialCipher.forTest(KEY_A, "k0", null, null);
        String oldVersioned = oldCipher.encrypt("versioned-old");
        assertThat(oldVersioned).startsWith("v1:k0:");

        CredentialCipher rotated = CredentialCipher.forTest(KEY_B, "k1", KEY_A, "k0");
        assertThat(rotated.decrypt(oldVersioned)).isEqualTo("versioned-old");
    }

    @Test
    void reencryptPreservesPlaintextAndIsIdempotent() {
        CredentialCipher oldCipher = CredentialCipher.forTest(KEY_A);
        String legacy = oldCipher.encryptLegacyUnversioned("reencrypt-me");

        CredentialCipher rotated = CredentialCipher.forTest(KEY_B, "k1", KEY_A, "k0");
        String once = rotated.reencryptIfNeeded(legacy);
        assertThat(once).startsWith("v1:k1:");
        assertThat(rotated.decrypt(once)).isEqualTo("reencrypt-me");
        assertThat(rotated.needsReencryption(once)).isFalse();

        String twice = rotated.reencryptIfNeeded(once);
        assertThat(twice).isEqualTo(once);
    }

    @Test
    void missingPreviousKeyFailsSafelyForForeignCiphertext() {
        CredentialCipher oldCipher = CredentialCipher.forTest(KEY_A, "k0", null, null);
        String foreign = oldCipher.encrypt("foreign");

        CredentialCipher activeOnly = CredentialCipher.forTest(KEY_B, "k1", null, null);
        assertThatThrownBy(() -> activeOnly.decrypt(foreign))
                .isInstanceOf(ApiException.class)
                .hasMessage("Could not decrypt credentials")
                .hasMessageNotContaining("foreign")
                .hasMessageNotContaining(KEY_A);
    }

    @Test
    void incorrectKeyFailsWithoutLeakingPlaintext() {
        CredentialCipher cipher = CredentialCipher.forTest(KEY_A);
        String encrypted = cipher.encrypt("top-secret");
        CredentialCipher wrong = CredentialCipher.forTest(KEY_B, "k0", null, null);
        assertThatThrownBy(() -> wrong.decrypt(encrypted))
                .isInstanceOf(ApiException.class)
                .hasMessage("Could not decrypt credentials")
                .hasMessageNotContaining("top-secret");
    }

    @Test
    void rejectsBlankKeyMaterial() {
        assertThatThrownBy(() -> CredentialCipher.forTest(" "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("encryption-key");
    }
}
