package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class MyntraUrlSafetyTest {

    @Test
    void rejectsLoopbackUnlessLocalDestinationsAreExplicitlyAllowed() {
        MyntraProperties locked = new MyntraProperties();
        locked.setAllowLocalDestinations(false);
        locked.setAllowedBaseUrlHosts(List.of());

        assertThatThrownBy(() -> MyntraUrlSafety.validate(URI.create("http://127.0.0.1:8080"), "baseUrl", locked))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("prohibited destination")
                .hasMessageNotContaining("127.0.0.1");

        MyntraProperties local = new MyntraProperties();
        local.setAllowLocalDestinations(true);
        local.setAllowedBaseUrlHosts(List.of());
        assertThatCode(() -> MyntraUrlSafety.validate(URI.create("http://127.0.0.1:8080"), "baseUrl", local))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsLinkLocalAndPrivateAddresses() {
        MyntraProperties properties = new MyntraProperties();
        properties.setAllowLocalDestinations(false);
        properties.setAllowedBaseUrlHosts(List.of());

        assertThatThrownBy(() -> MyntraUrlSafety.validate(URI.create("http://169.254.169.254/"), "baseUrl", properties))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("prohibited destination");
        assertThatThrownBy(() -> MyntraUrlSafety.validate(URI.create("http://10.0.0.8/"), "baseUrl", properties))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("prohibited destination");
        assertThatThrownBy(() -> MyntraUrlSafety.validate(URI.create("http://192.168.1.10/"), "baseUrl", properties))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("prohibited destination");
    }

    @Test
    void allowlistedLocalHostIsAcceptedInControlledTestEnvironment() {
        MyntraProperties properties = new MyntraProperties();
        properties.setAllowLocalDestinations(true);
        properties.setAllowedBaseUrlHosts(List.of("localhost"));

        assertThatCode(() -> MyntraUrlSafety.validate(URI.create("http://localhost:9"), "baseUrl", properties))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> MyntraUrlSafety.validate(URI.create("http://127.0.0.1:9"), "baseUrl", properties))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("allowed-base-url-hosts");
    }

    @Test
    void unresolvedHostsAreRejectedWithoutLeakingDetails() {
        MyntraProperties properties = new MyntraProperties();
        properties.setAllowLocalDestinations(false);
        properties.setAllowedBaseUrlHosts(List.of());

        assertThatThrownBy(() ->
                        MyntraUrlSafety.validate(
                                URI.create("http://no-such-host.invalid."), "baseUrl", properties))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("could not be resolved")
                .hasMessageNotContaining("no-such-host");
    }
}
