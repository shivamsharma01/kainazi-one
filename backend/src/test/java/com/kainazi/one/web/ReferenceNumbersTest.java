package com.kainazi.one.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ReferenceNumbersTest {

    @Test
    void allocatesDistinctCandidatesMatchingFormat() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            String value = ReferenceNumbers.allocate("ORD", 0xFFFF, seen::contains);
            assertThat(value).matches("ORD-[A-Z0-9]+-[A-Z0-9]+");
            seen.add(value);
        }
        assertThat(seen).hasSize(20);
    }

    @Test
    void retriesWhenCandidateAlreadyUsedThenSucceeds() {
        AtomicInteger checks = new AtomicInteger();
        String value = ReferenceNumbers.allocate("FF", 0xFFF, candidate -> checks.getAndIncrement() < 2);
        assertThat(value).startsWith("FF-");
        assertThat(checks.get()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void failsWhenAllAttemptsCollide() {
        assertThatThrownBy(() -> ReferenceNumbers.allocate("BAT", 0xFFF, candidate -> true))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getStatus())
                .isEqualTo(500);
    }
}
