package com.kainazi.one.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class SecuritySecretsValidatorTest {

    @Test
    void acceptsStrongSecretsWhenDevelopmentDefaultsAreDisallowed() {
        SecuritySecretsValidator validator = validator(
                "prod-jwt-secret-value-at-least-32b!!",
                "prod-encryption-key-at-least-32b!!!!",
                false);

        assertThatCode(validator::validate).doesNotThrowAnyException();
    }

    @Test
    void rejectsMissingJwtSecret() {
        SecuritySecretsValidator validator = validator("", "prod-encryption-key-at-least-32b!!!!", false);

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("kainazi.jwt.secret")
                .hasMessageNotContaining("prod-encryption");
    }

    @Test
    void rejectsMissingEncryptionKey() {
        SecuritySecretsValidator validator = validator("prod-jwt-secret-value-at-least-32b!!", " ", false);

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("kainazi.secrets.encryption-key");
    }

    @Test
    void rejectsShortSecrets() {
        SecuritySecretsValidator validator = validator("too-short", "also-too-short-still", false);

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void rejectsKnownDevelopmentDefaultsOutsideLocalProfile() {
        SecuritySecretsValidator validator = validator(
                SecuritySecretsProperties.LOCAL_JWT_SECRET,
                "prod-encryption-key-at-least-32b!!!!",
                false);

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("development default")
                .hasMessageNotContaining(SecuritySecretsProperties.LOCAL_JWT_SECRET);
    }

    @Test
    void localProfileMayUseDevelopmentDefaults() {
        SecuritySecretsValidator validator = validator(
                SecuritySecretsProperties.LOCAL_JWT_SECRET,
                SecuritySecretsProperties.LOCAL_ENCRYPTION_KEY,
                true);

        assertThatCode(validator::validate).doesNotThrowAnyException();
    }

    private static SecuritySecretsValidator validator(String jwt, String encryption, boolean allowDev) {
        JwtProperties jwtProperties = new JwtProperties(jwt, Duration.ofMinutes(15), Duration.ofDays(7));
        SecuritySecretsProperties secrets = new SecuritySecretsProperties();
        secrets.setEncryptionKey(encryption);
        secrets.setAllowDevelopmentDefaults(allowDev);
        return new SecuritySecretsValidator(jwtProperties, secrets);
    }
}
