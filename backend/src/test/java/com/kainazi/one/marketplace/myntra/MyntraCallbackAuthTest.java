package com.kainazi.one.marketplace.myntra;

import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.mockify;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.production;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MyntraCallbackAuthTest {

    private MyntraCredentials withKey(MyntraCredentials base, String key) {
        return new MyntraCredentials(
                base.connectionId(), base.tenantId(), base.merchantId(), base.secretKey(), base.environment(),
                base.baseUrl(), null, base.productionBaseUrl(), base.productionBaseUrlConfigured(), null, null, null, null,
                null, key, base.inventoryAvailableMode(), null);
    }

    @Test
    void configuredKeyMustMatchExactly() {
        MyntraCredentials credentials = withKey(mockify("http://x"), "cb-key-1");

        assertThat(MyntraCallbackAuth.isAuthorized(credentials, "cb-key-1")).isTrue();
        assertThat(MyntraCallbackAuth.isAuthorized(credentials, "cb-key-2")).isFalse();
        assertThat(MyntraCallbackAuth.isAuthorized(credentials, "")).isFalse();
        assertThat(MyntraCallbackAuth.isAuthorized(credentials, null)).isFalse();
    }

    @Test
    void missingCallbackKeyIsNeverAcceptedForMockifyOrProduction() {
        assertThat(MyntraCallbackAuth.isAuthorized(withKey(mockify("http://x"), null), null)).isFalse();
        assertThat(MyntraCallbackAuth.isAuthorized(withKey(mockify("http://x"), ""), "any")).isFalse();
        assertThat(MyntraCallbackAuth.isAuthorized(withKey(production(null, "https://p.example", false), null), null))
                .isFalse();
        assertThat(MyntraCallbackAuth.isAuthorized(withKey(production(null, "https://p.example", false), "k"), "k"))
                .isTrue();
    }
}
