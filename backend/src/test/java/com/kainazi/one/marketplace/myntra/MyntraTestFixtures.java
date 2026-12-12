package com.kainazi.one.marketplace.myntra;

import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/** Shared builders for Myntra unit tests. Secrets are obvious placeholders. */
final class MyntraTestFixtures {

    static final JsonMapper MAPPER = JsonMapper.builder().build();
    static final UUID TENANT = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    static final UUID CONNECTION = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private MyntraTestFixtures() {
    }

    static MyntraCredentials mockify(String baseUrl) {
        return new MyntraCredentials(
                CONNECTION, TENANT, "TEST-MERCHANT", "test-secret", MyntraEnvironment.MOCKIFY, baseUrl, null, null, false,
                "Myntra", "test-partner", null, null, null, null, InventoryAvailableMode.ON_HAND_MINUS_RESERVED, null);
    }

    static MyntraCredentials mockifyWithToken(String baseUrl) {
        return mockify(baseUrl).withTokens("test-access", "test-refresh", null);
    }

    static MyntraCredentials production(String baseUrl, String productionBaseUrl, boolean configuredFlag) {
        return new MyntraCredentials(
                CONNECTION, TENANT, "TEST-MERCHANT", "test-secret", MyntraEnvironment.PRODUCTION, baseUrl, null,
                productionBaseUrl, configuredFlag, "Myntra", "test-partner", "test-access", "test-refresh", null, null,
                InventoryAvailableMode.ON_HAND, null);
    }

    static MyntraProperties properties() {
        MyntraProperties properties = new MyntraProperties();
        // Unit tests exercise localhost HttpServer URLs; keep IP SSRF on unless a host allowlist is set.
        properties.setAllowLocalDestinations(true);
        properties.setAllowedBaseUrlHosts(java.util.List.of());
        return properties;
    }

    static MyntraRequestFactory factory() {
        return new MyntraRequestFactory(MAPPER, properties(), java.time.Clock.fixed(
                java.time.Instant.parse("2026-01-12T06:30:00Z"), java.time.ZoneOffset.UTC));
    }
}
