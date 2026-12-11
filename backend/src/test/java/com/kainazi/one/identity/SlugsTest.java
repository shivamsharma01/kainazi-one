package com.kainazi.one.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;

class SlugsTest {

    @Test
    void normalizesCompanyNames() {
        assertEquals("acme-footwear", Slugs.fromName(" Acme Footwear "));
        assertEquals("company", Slugs.fromName("***"));
    }

    @Test
    void appendsSuffixWhenSlugIsTaken() {
        Set<String> taken = Set.of("acme-footwear", "acme-footwear-2");
        assertEquals("acme-footwear-3", Slugs.unique("acme-footwear", taken::contains));
        assertEquals("other-co", Slugs.unique("other-co", taken::contains));
    }
}
