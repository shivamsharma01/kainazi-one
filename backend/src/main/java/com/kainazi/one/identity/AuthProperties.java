package com.kainazi.one.identity;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kainazi.auth")
public record AuthProperties(
        boolean refreshCookieSecure,
        int loginMaxFailures,
        Duration loginFailureWindow,
        int loginAttemptCacheMaxSize,
        Duration refreshReuseFamilyRevokeAfter) {

    public AuthProperties {
        if (loginMaxFailures < 1) {
            throw new IllegalArgumentException("kainazi.auth.login-max-failures must be >= 1");
        }
        if (loginFailureWindow == null || loginFailureWindow.isNegative() || loginFailureWindow.isZero()) {
            throw new IllegalArgumentException("kainazi.auth.login-failure-window must be positive");
        }
        if (loginAttemptCacheMaxSize < 100) {
            throw new IllegalArgumentException("kainazi.auth.login-attempt-cache-max-size must be >= 100");
        }
        if (refreshReuseFamilyRevokeAfter == null || refreshReuseFamilyRevokeAfter.isNegative()) {
            throw new IllegalArgumentException(
                    "kainazi.auth.refresh-reuse-family-revoke-after must be zero or positive");
        }
    }
}
