package com.kainazi.one.security;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Fail-closed startup checks for JWT and credential-encryption secrets.
 * Never logs or embeds the secret values in exception messages.
 */
@Component
@EnableConfigurationProperties({JwtProperties.class, SecuritySecretsProperties.class})
public class SecuritySecretsValidator {

    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties jwtProperties;
    private final SecuritySecretsProperties secretsProperties;

    public SecuritySecretsValidator(JwtProperties jwtProperties, SecuritySecretsProperties secretsProperties) {
        this.jwtProperties = jwtProperties;
        this.secretsProperties = secretsProperties;
    }

    @PostConstruct
    public void validate() {
        validateSecret("kainazi.jwt.secret", jwtProperties.secret(), SecuritySecretsProperties.LOCAL_JWT_SECRET);
        validateSecret(
                "kainazi.secrets.encryption-key",
                secretsProperties.getEncryptionKey(),
                SecuritySecretsProperties.LOCAL_ENCRYPTION_KEY);
        String previous = secretsProperties.getPreviousEncryptionKey();
        if (previous != null && !previous.isBlank()) {
            validateSecret(
                    "kainazi.secrets.previous-encryption-key",
                    previous,
                    SecuritySecretsProperties.LOCAL_ENCRYPTION_KEY);
        }
    }

    private void validateSecret(String property, String value, String knownLocalDefault) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    property + " is required. Set the environment variable or activate the local profile for development.");
        }
        int bytes = value.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < MIN_SECRET_BYTES) {
            throw new IllegalStateException(property + " must be at least " + MIN_SECRET_BYTES + " bytes");
        }
        if (!secretsProperties.isAllowDevelopmentDefaults() && isKnownDevelopmentSecret(value, knownLocalDefault)) {
            throw new IllegalStateException(
                    property
                            + " is set to a known development default. Configure a unique secret for this environment.");
        }
        if (containsControlCharacters(value)) {
            throw new IllegalStateException(property + " contains invalid characters");
        }
    }

    private static boolean isKnownDevelopmentSecret(String value, String knownLocalDefault) {
        Set<String> banned = new LinkedHashSet<>();
        banned.add(knownLocalDefault);
        banned.add(SecuritySecretsProperties.LOCAL_JWT_SECRET);
        banned.add(SecuritySecretsProperties.LOCAL_ENCRYPTION_KEY);
        banned.add("test-secret-value-that-is-32bytes!");
        banned.add("test-shipping-secret-key-32bytes!!");
        banned.add("changeme");
        banned.add("password");
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (String candidate : banned) {
            if (candidate.equalsIgnoreCase(value) || candidate.toLowerCase(Locale.ROOT).equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsControlCharacters(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
