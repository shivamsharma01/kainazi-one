package com.kainazi.one.crypto;

import com.kainazi.one.web.ApiException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * AES-GCM credential encryption with explicit ciphertext versioning for key rotation.
 *
 * <p>Format: {@code v1:<keyId>:<base64(iv ‖ ciphertext+tag)>}. Legacy values without a version
 * prefix are decrypted with the active key, then the previous key if configured.
 */
@Component
public class CredentialCipher {

    public static final String VERSION = "v1";
    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;
    private static final Pattern KEY_ID = Pattern.compile("[a-zA-Z0-9_-]{1,32}");

    private final String activeKeyId;
    private final SecretKey activeKey;
    private final String previousKeyId;
    private final SecretKey previousKey;
    private final Map<String, SecretKey> keysById = new LinkedHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public CredentialCipher(
            @Value("${kainazi.secrets.encryption-key}") String encryptionKey,
            @Value("${kainazi.secrets.encryption-key-id:k0}") String encryptionKeyId,
            @Value("${kainazi.secrets.previous-encryption-key:}") String previousEncryptionKey,
            @Value("${kainazi.secrets.previous-encryption-key-id:prev}") String previousEncryptionKeyId) {
        this.activeKeyId = normalizeKeyId(encryptionKeyId, "k0");
        this.activeKey = deriveKey(requireKeyMaterial(encryptionKey));
        this.keysById.put(this.activeKeyId, this.activeKey);

        if (previousEncryptionKey != null && !previousEncryptionKey.isBlank()) {
            this.previousKeyId = normalizeKeyId(previousEncryptionKeyId, "prev");
            if (this.previousKeyId.equals(this.activeKeyId)) {
                throw new IllegalStateException(
                        "kainazi.secrets.previous-encryption-key-id must differ from encryption-key-id");
            }
            this.previousKey = deriveKey(previousEncryptionKey);
            this.keysById.put(this.previousKeyId, this.previousKey);
        } else {
            this.previousKeyId = null;
            this.previousKey = null;
        }
    }

    /** Package-visible factory for unit tests (single active key). */
    static CredentialCipher forTest(String activeKeyMaterial) {
        return forTest(activeKeyMaterial, "k0", null, null);
    }

    /** Package-visible factory for dual-key rotation unit tests. */
    static CredentialCipher forTest(
            String activeKeyMaterial, String activeKeyId, String previousKeyMaterial, String previousKeyId) {
        return new CredentialCipher(
                activeKeyMaterial,
                activeKeyId,
                previousKeyMaterial == null ? "" : previousKeyMaterial,
                previousKeyId == null ? "prev" : previousKeyId);
    }

    private static String requireKeyMaterial(String encryptionKey) {
        if (encryptionKey == null || encryptionKey.isBlank()) {
            throw new IllegalStateException("kainazi.secrets.encryption-key must be configured");
        }
        if (encryptionKey.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("kainazi.secrets.encryption-key must be at least 32 bytes");
        }
        return encryptionKey;
    }

    /** Produces unversioned ciphertext with the active key (legacy compatibility / tests). */
    public String encryptLegacyUnversioned(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, activeKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException ex) {
            throw new ApiException(500, "Could not encrypt credentials");
        }
    }

    public String activeKeyId() {
        return activeKeyId;
    }

    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, activeKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);
            String encoded = Base64.getEncoder().encodeToString(buffer.array());
            return VERSION + ":" + activeKeyId + ":" + encoded;
        } catch (GeneralSecurityException ex) {
            throw new ApiException(500, "Could not encrypt credentials");
        }
    }

    public String decrypt(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        ParsedCiphertext parsed = parse(encoded);
        if (parsed.keyId() != null) {
            SecretKey key = keysById.get(parsed.keyId());
            if (key == null) {
                throw new ApiException(500, "Could not decrypt credentials");
            }
            return decryptRaw(parsed.payload(), key);
        }
        // Legacy (unversioned): try active, then previous.
        try {
            return decryptRaw(parsed.payload(), activeKey);
        } catch (ApiException activeFailed) {
            if (previousKey == null) {
                throw activeFailed;
            }
            return decryptRaw(parsed.payload(), previousKey);
        }
    }

    /** True when ciphertext is legacy or was produced with a non-active key. */
    public boolean needsReencryption(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return false;
        }
        ParsedCiphertext parsed = parse(encoded);
        if (parsed.keyId() == null) {
            return true;
        }
        return !activeKeyId.equals(parsed.keyId());
    }

    /**
     * Decrypts then encrypts with the active key when needed. Returns the original string when already
     * on the active key (idempotent; callers can compare references/equality to skip DB writes).
     */
    public String reencryptIfNeeded(String encoded) {
        if (!needsReencryption(encoded)) {
            return encoded;
        }
        String plaintext = decrypt(encoded);
        if (plaintext == null) {
            throw new ApiException(500, "Could not decrypt credentials");
        }
        return encrypt(plaintext);
    }

    private String decryptRaw(byte[] raw, SecretKey key) {
        try {
            ByteBuffer buffer = ByteBuffer.wrap(raw);
            if (buffer.remaining() <= IV_BYTES) {
                throw new ApiException(500, "Could not decrypt credentials");
            }
            byte[] iv = new byte[IV_BYTES];
            buffer.get(iv);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new ApiException(500, "Could not decrypt credentials");
        }
    }

    private static ParsedCiphertext parse(String encoded) {
        if (encoded.startsWith(VERSION + ":")) {
            String rest = encoded.substring(VERSION.length() + 1);
            int sep = rest.indexOf(':');
            if (sep <= 0 || sep == rest.length() - 1) {
                throw new ApiException(500, "Could not decrypt credentials");
            }
            String keyId = rest.substring(0, sep);
            if (!KEY_ID.matcher(keyId).matches()) {
                throw new ApiException(500, "Could not decrypt credentials");
            }
            String body = rest.substring(sep + 1);
            try {
                return new ParsedCiphertext(keyId, Base64.getDecoder().decode(body));
            } catch (IllegalArgumentException ex) {
                throw new ApiException(500, "Could not decrypt credentials");
            }
        }
        try {
            return new ParsedCiphertext(null, Base64.getDecoder().decode(encoded));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(500, "Could not decrypt credentials");
        }
    }

    private static SecretKey deriveKey(String passphrase) {
        if (passphrase.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("encryption key material must be at least 32 bytes");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(passphrase.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(digest, "AES");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not initialize credential cipher", ex);
        }
    }

    private static String normalizeKeyId(String keyId, String defaultId) {
        String value = keyId == null || keyId.isBlank() ? defaultId : keyId.trim();
        if (!KEY_ID.matcher(value).matches()) {
            throw new IllegalStateException("encryption key id must be 1–32 letters, digits, _ or -");
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private record ParsedCiphertext(String keyId, byte[] payload) {
    }
}
