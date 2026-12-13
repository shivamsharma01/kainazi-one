package com.kainazi.one.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PackageReferenceTest {

    @Test
    void truncatesWithoutThrowingWhenGeneratedReferenceIsShort() {
        assertThat(FulfillmentService.truncatePackageReference("PKG-ABC")).isEqualTo("PKG-ABC");
        assertThat(FulfillmentService.truncatePackageReference("PKG-SHORT-1")).isEqualTo("PKG-SHORT-1");
    }

    @Test
    void truncatesLongReferencesToColumnLimit() {
        String longRef = "PKG-" + "X".repeat(50);
        assertThat(FulfillmentService.truncatePackageReference(longRef)).hasSize(40);
    }

    @Test
    void blankFallsBackToPkg() {
        assertThat(FulfillmentService.truncatePackageReference("  ")).isEqualTo("PKG");
        assertThat(FulfillmentService.truncatePackageReference(null)).isEqualTo("PKG");
    }
}
