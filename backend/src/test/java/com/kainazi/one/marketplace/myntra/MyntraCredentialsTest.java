package com.kainazi.one.marketplace.myntra;

import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.MAPPER;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.mockify;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.production;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class MyntraCredentialsTest {

    @Test
    void parsesStoredJsonWithDefaults() {
        MyntraCredentials parsed = MyntraCredentials.parse(MAPPER, """
                {"merchantId":"M1","secretKey":"test-secret"}
                """);

        assertThat(parsed.merchantId()).isEqualTo("M1");
        assertThat(parsed.environment()).isEqualTo(MyntraEnvironment.MOCKIFY);
        assertThat(parsed.inventoryAvailableMode()).isEqualTo(InventoryAvailableMode.ON_HAND_MINUS_RESERVED);
        assertThat(parsed.effectivePartnerStore()).isEqualTo("Myntra");
        assertThat(parsed.processingSlaDefault()).isNull();
        assertThat(parsed.connectionId()).isNull();
    }

    @Test
    void parsesAllDocumentedFieldsAndInjectedContext() {
        MyntraCredentials parsed = MyntraCredentials.parse(MAPPER, """
                {
                  "merchantId":"M1","secretKey":"test-secret","environment":"production",
                  "baseUrl":"https://b.example","productionBaseUrl":"https://p.example","productionBaseUrlConfigured":true,
                  "partnerStore":"MYNTRA","mockingPartnerName":"pn","accessToken":"a","refreshToken":"r",
                  "tokenExpiresAt":"2030-01-01T00:00:00Z","callbackApiKey":"cb","inventoryAvailableMode":"ON_HAND",
                  "processingSlaDefault":4,
                  "connectionId":"00000000-0000-0000-0000-0000000000c1","tenantId":"00000000-0000-0000-0000-0000000000a1"
                }
                """);

        assertThat(parsed.environment()).isEqualTo(MyntraEnvironment.PRODUCTION);
        assertThat(parsed.tokenExpiresAt()).isEqualTo(Instant.parse("2030-01-01T00:00:00Z"));
        assertThat(parsed.inventoryAvailableMode()).isEqualTo(InventoryAvailableMode.ON_HAND);
        assertThat(parsed.processingSlaDefault()).isEqualTo(4);
        assertThat(parsed.connectionId()).isEqualTo(MyntraTestFixtures.CONNECTION);
        assertThat(parsed.tenantId()).isEqualTo(MyntraTestFixtures.TENANT);
        assertThat(parsed.partnerStore()).isEqualTo("MYNTRA");
    }

    @Test
    void rejectsGarbageWithoutEchoingContent() {
        assertThatThrownBy(() -> MyntraCredentials.parse(MAPPER, "not-json{secret}"))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining(MyntraException.CREDENTIALS_INVALID)
                .hasMessageNotContaining("not-json");
        assertThatThrownBy(() -> MyntraCredentials.parse(MAPPER, "[1]")).isInstanceOf(MyntraException.class);
        assertThatThrownBy(() -> MyntraCredentials.parse(MAPPER, "{\"environment\":\"SANDBOX\"}"))
                .isInstanceOf(MyntraException.class);
        assertThatThrownBy(() -> MyntraCredentials.parse(MAPPER, " ")).isInstanceOf(MyntraException.class);
    }

    @Test
    void mockifyDefaultsToTheStagingBaseUrl() {
        MyntraCredentials credentials = new MyntraCredentials(
                null, null, "M", "s", MyntraEnvironment.MOCKIFY, null, null, null, false, null, null, null, null, null,
                null, InventoryAvailableMode.ON_HAND, null);

        assertThat(credentials.resolveBaseUri(properties()).toString()).isEqualTo("http://pretrtest-neo.myntapi.com");
    }

    @Test
    void productionWithoutAnyProductionUrlIsRefusedWithClearError() {
        MyntraCredentials noUrl = production(null, null, false);
        MyntraCredentials stagingOnly = production("http://pretrtest-neo.myntapi.com", null, false);
        // baseUrl alone is not enough: the explicit flag is required to treat baseUrl as production.
        MyntraCredentials unflagged = production("https://example.com", null, false);

        for (MyntraCredentials credentials : new MyntraCredentials[] {noUrl, stagingOnly, unflagged}) {
            assertThatThrownBy(() -> credentials.resolveBaseUri(properties()))
                    .isInstanceOf(MyntraException.class)
                    .hasMessageStartingWith(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED)
                    .satisfies(ex -> assertThat(((MyntraException) ex).getStatus()).isEqualTo(409));
        }
    }

    @Test
    void productionRefusesHttpAndStagingOrMockifyHosts() {
        assertThatThrownBy(() -> production(null, "http://example.com", false).resolveBaseUri(properties()))
                .hasMessageStartingWith(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED)
                .hasMessageContaining("HTTPS");
        assertThatThrownBy(() -> production("http://pretrtest-neo.myntapi.com", null, true).resolveBaseUri(properties()))
                .hasMessageStartingWith(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED);
        assertThatThrownBy(() -> production(null, "https://pretrtest-neo.myntapi.com", false).resolveBaseUri(properties()))
                .hasMessageStartingWith(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED)
                .hasMessageContaining("staging");
        assertThatThrownBy(() -> production(null, "https://mockify.myntrainfo.com", false).resolveBaseUri(properties()))
                .hasMessageStartingWith(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED);
    }

    @Test
    void productionAcceptsExplicitProductionUrlOrFlaggedBaseUrl() {
        // Use the IANA example.com host (public documentation address) so DNS resolution succeeds in CI.
        assertThat(production(null, "https://example.com/", false).resolveBaseUri(properties()).getHost())
                .isEqualTo("example.com");
        assertThat(production("https://example.com", null, true).resolveBaseUri(properties()).getHost())
                .isEqualTo("example.com");
        // productionBaseUrl wins over a staging baseUrl left in the record.
        assertThat(production("http://pretrtest-neo.myntapi.com", "https://example.com", false)
                        .resolveBaseUri(properties())
                        .getHost())
                .isEqualTo("example.com");
    }

    @Test
    void simulatorUriIsRefusedForProductionAndAllowedForMockify() {
        assertThatThrownBy(() -> production(null, "https://example.com", true).resolveSimulatorUri(properties()))
                .isInstanceOf(MyntraException.class)
                .hasMessageStartingWith(MyntraException.SIMULATOR_NOT_ALLOWED_IN_PRODUCTION)
                .satisfies(ex -> assertThat(((MyntraException) ex).getStatus()).isEqualTo(403));

        assertThat(mockify("http://localhost:1").resolveSimulatorUri(properties()).toString()).isEqualTo("http://localhost:1");
    }

    @Test
    void invalidUrlsAndUserInfoAreRejected() {
        assertThatThrownBy(() -> mockify("ftp://x.example").resolveBaseUri(properties()))
                .isInstanceOf(MyntraException.class);
        assertThatThrownBy(() -> mockify("http://user:pw@x.example").resolveBaseUri(properties()))
                .isInstanceOf(MyntraException.class);
        assertThatThrownBy(() -> mockify("not a url").resolveBaseUri(properties())).isInstanceOf(MyntraException.class);
    }

    @Test
    void hostAllowListIsEnforcedWhenConfigured() {
        MyntraProperties properties = properties();
        properties.setAllowedBaseUrlHosts(java.util.List.of("localhost"));
        properties.setAllowLocalDestinations(true);

        assertThat(mockify("http://localhost:9").resolveBaseUri(properties)).isNotNull();
        assertThatThrownBy(() -> mockify("http://169.254.169.254").resolveBaseUri(properties))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("allowed-base-url-hosts");
    }

    @Test
    void maskedViewAndToStringNeverExposeSecrets() {
        MyntraCredentials credentials = new MyntraCredentials(
                MyntraTestFixtures.CONNECTION, MyntraTestFixtures.TENANT, "M1", "test-secret-12345678", MyntraEnvironment.MOCKIFY,
                "http://x.example", null, null, false, "Myntra", null, "access-token-value", "refresh-token-value", null,
                "callback-key-value", InventoryAvailableMode.ON_HAND, null);

        String text = credentials.toString() + credentials.masked();

        assertThat(text)
                .doesNotContain("test-secret-12345678")
                .doesNotContain("access-token-value")
                .doesNotContain("refresh-token-value")
                .doesNotContain("callback-key-value");
        assertThat(credentials.masked().secretKeyConfigured()).isTrue();
        assertThat(credentials.masked().secretKeyMasked()).isEqualTo("****78");
        assertThat(credentials.masked().accessTokenPresent()).isTrue();
        assertThat(credentials.masked().refreshTokenPresent()).isTrue();
        assertThat(credentials.masked().callbackApiKeyConfigured()).isTrue();
        assertThat(MAPPER.writeValueAsString(credentials.masked()))
                .doesNotContain("test-secret-12345678")
                .doesNotContain("access-token-value");
        assertThat(MyntraCredentials.mask("short")).isEqualTo("****");
        assertThat(MyntraCredentials.mask(null)).isNull();
    }

    @Test
    void storedJsonRoundTripsAndOmitsInjectedContext() {
        MyntraCredentials credentials = production("https://b.example", "https://p.example", true);

        JsonNode json = credentials.toStoredJson(MAPPER);

        assertThat(json.has("connectionId")).isFalse();
        assertThat(json.has("tenantId")).isFalse();
        MyntraCredentials back = MyntraCredentials.parse(MAPPER, json.toString());
        assertThat(back.environment()).isEqualTo(MyntraEnvironment.PRODUCTION);
        assertThat(back.productionBaseUrl()).isEqualTo("https://p.example");
        assertThat(back.productionBaseUrlConfigured()).isTrue();
        assertThat(back.inventoryAvailableMode()).isEqualTo(InventoryAvailableMode.ON_HAND);
    }

    @Test
    void redactorRemovesEverySecretFromText() {
        MyntraCredentials credentials = new MyntraCredentials(
                null, null, "M1", "partner-key-abc", MyntraEnvironment.MOCKIFY, null, null, null, false, null, null,
                "access-xyz-123", "refresh-xyz-456", null, "callback-xyz-789", InventoryAvailableMode.ON_HAND, null);

        String redacted = MyntraRedactor.redact(
                "bad partner-key-abc / access-xyz-123 / refresh-xyz-456 / callback-xyz-789", credentials);

        assertThat(redacted).isEqualTo("bad **** / **** / **** / ****");
    }

    @Test
    void mockingHeaderRuleIsEnvironmentBound() {
        assertThat(mockify("http://x").sendsMockingHeader()).isTrue();
        assertThat(production(null, "https://p.example", false).sendsMockingHeader()).isFalse();
    }
}
