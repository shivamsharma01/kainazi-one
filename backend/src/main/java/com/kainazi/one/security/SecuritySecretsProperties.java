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

    private boolean allowDevelopmentDefaults = false;

    public String getEncryptionKey() {
        return encryptionKey;
    }

    public void setEncryptionKey(String encryptionKey) {
        this.encryptionKey = encryptionKey;
    }

    public boolean isAllowDevelopmentDefaults() {
        return allowDevelopmentDefaults;
    }

    public void setAllowDevelopmentDefaults(boolean allowDevelopmentDefaults) {
        this.allowDevelopmentDefaults = allowDevelopmentDefaults;
    }
}
