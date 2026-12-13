package com.kainazi.one.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kainazi.secrets")
public class SecuritySecretsProperties {

    /**
     * Known local-only placeholder values. Rejected when {@link #allowDevelopmentDefaults} is false.
     */
    public static final String LOCAL_JWT_SECRET = "local-dev-only-change-me-32bytes!!";

    public static final String LOCAL_ENCRYPTION_KEY = "local-dev-only-shipping-secret-key!!";

    private String encryptionKey = "";

    /** Logical id embedded in versioned ciphertext ({@code v1:<id>:...}). */
    private String encryptionKeyId = "k0";

    /** Previous key material kept only during rotation windows. */
    private String previousEncryptionKey = "";

    private String previousEncryptionKeyId = "prev";

    /**
     * When true, on startup re-encrypts stored channel/courier credentials that are not yet on the
     * active key. Safe to leave false after rotation completes.
     */
    private boolean reencryptOnStartup = false;

    private boolean allowDevelopmentDefaults = false;

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public String getEncryptionKeyId() {
        return encryptionKeyId;
    }

    public void setEncryptionKeyId(String encryptionKeyId) {
        this.encryptionKeyId = encryptionKeyId;
    }

    public String getPreviousEncryptionKey() {
        return previousEncryptionKey;
    }

    public void setPreviousEncryptionKey(String previousEncryptionKey) {
        this.previousEncryptionKey = previousEncryptionKey;
    }

    public String getPreviousEncryptionKeyId() {
        return previousEncryptionKeyId;
    }

    public void setPreviousEncryptionKeyId(String previousEncryptionKeyId) {
        this.previousEncryptionKeyId = previousEncryptionKeyId;
    }

    public boolean isReencryptOnStartup() {
        return reencryptOnStartup;
    }

    public void setReencryptOnStartup(boolean reencryptOnStartup) {
        this.reencryptOnStartup = reencryptOnStartup;
    }

    public boolean isAllowDevelopmentDefaults() {
        return allowDevelopmentDefaults;
    }

    public void setAllowDevelopmentDefaults(boolean allowDevelopmentDefaults) {
        this.allowDevelopmentDefaults = allowDevelopmentDefaults;
    }
}
