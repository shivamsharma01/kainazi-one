package com.kainazi.one.config;

import jakarta.annotation.PostConstruct;
import java.util.Arrays;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fail-closed production checks beyond JWT/encryption secrets.
 * Never logs secret values.
 */
@Component
@Profile("prod")
public class ProductionSafetyValidator {

    private final Environment environment;
    private final boolean allowDevelopmentDefaults;
    private final boolean mockMarketplaceEnabled;
    private final boolean allowLocalDestinations;
    private final boolean cookieSecure;
    private final String corsOrigins;
    private final String datasourceUrl;
    private final String datasourcePassword;

    public ProductionSafetyValidator(
            Environment environment,
            @Value("${kainazi.secrets.allow-development-defaults:false}") boolean allowDevelopmentDefaults,
            @Value("${kainazi.marketplace.mock.enabled:false}") boolean mockMarketplaceEnabled,
            @Value("${kainazi.myntra.allow-local-destinations:false}") boolean allowLocalDestinations,
            @Value("${kainazi.auth.refresh-cookie-secure:false}") boolean cookieSecure,
            @Value("${kainazi.cors.allowed-origins:}") String corsOrigins,
            @Value("${spring.datasource.url:}") String datasourceUrl,
            @Value("${spring.datasource.password:}") String datasourcePassword) {
        this.environment = environment;
        this.allowDevelopmentDefaults = allowDevelopmentDefaults;
        this.mockMarketplaceEnabled = mockMarketplaceEnabled;
        this.allowLocalDestinations = allowLocalDestinations;
        this.cookieSecure = cookieSecure;
        this.corsOrigins = corsOrigins;
        this.datasourceUrl = datasourceUrl;
        this.datasourcePassword = datasourcePassword;
    }

    @PostConstruct
    public void validate() {
        if (Arrays.stream(environment.getActiveProfiles()).anyMatch(p -> "local".equalsIgnoreCase(p))) {
            throw new IllegalStateException("Profiles 'prod' and 'local' must not be active together");
        }
        if (allowDevelopmentDefaults) {
            throw new IllegalStateException("kainazi.secrets.allow-development-defaults must be false in prod");
        }
        if (mockMarketplaceEnabled) {
            throw new IllegalStateException("kainazi.marketplace.mock.enabled must be false in prod");
        }
        if (allowLocalDestinations) {
            throw new IllegalStateException("kainazi.myntra.allow-local-destinations must be false in prod");
        }
        if (!cookieSecure) {
            throw new IllegalStateException("kainazi.auth.refresh-cookie-secure must be true in prod (HTTPS)");
        }
        validateCors(corsOrigins);
        validateDatasource(datasourceUrl, datasourcePassword);
    }

    static void validateCors(String corsOrigins) {
        if (corsOrigins == null || corsOrigins.isBlank()) {
            throw new IllegalStateException(
                    "kainazi.cors.allowed-origins / KAINAZI_CORS_ALLOWED_ORIGINS is required in prod");
        }
        String[] origins = Arrays.stream(corsOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
        if (origins.length == 0) {
            throw new IllegalStateException("kainazi.cors.allowed-origins must list at least one origin");
        }
        for (String origin : origins) {
            if ("*".equals(origin)) {
                throw new IllegalStateException("CORS wildcard '*' is not allowed with credentialed cookies");
            }
            String lower = origin.toLowerCase(Locale.ROOT);
            if (lower.startsWith("http://localhost") || lower.startsWith("http://127.0.0.1")) {
                throw new IllegalStateException(
                        "Production CORS origins must not use localhost; set KAINAZI_CORS_ALLOWED_ORIGINS to the HTTPS SPA origin");
            }
            if (lower.startsWith("http://") && !lower.contains("localhost") && !lower.contains("127.0.0.1")) {
                throw new IllegalStateException(
                        "Production CORS origins should use https:// (insecure http origin rejected)");
            }
        }
    }

    static void validateDatasource(String url, String password) {
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("SPRING_DATASOURCE_URL is required in prod");
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("SPRING_DATASOURCE_PASSWORD is required in prod");
        }
        String normalizedPassword = password.trim().toLowerCase(Locale.ROOT);
        if ("kainazi".equals(normalizedPassword) || "password".equals(normalizedPassword) || "root".equals(normalizedPassword)) {
            throw new IllegalStateException(
                    "SPRING_DATASOURCE_PASSWORD must not use a known development default in prod");
        }
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        if (lowerUrl.contains("usessl=false") || lowerUrl.contains("usessl=0")) {
            throw new IllegalStateException(
                    "SPRING_DATASOURCE_URL must not disable SSL in prod (remove useSSL=false)");
        }
    }
}
