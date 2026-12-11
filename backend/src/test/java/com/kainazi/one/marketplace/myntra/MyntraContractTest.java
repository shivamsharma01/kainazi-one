package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThat;

import com.kainazi.one.marketplace.myntra.MyntraContract.Classification;
import com.kainazi.one.marketplace.myntra.MyntraContract.Entry;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MyntraContractTest {

    @Test
    void numbersAreUniqueAndCoverTheAssignment() {
        var numbers = MyntraContract.ENTRIES.stream().map(Entry::number).collect(Collectors.toSet());

        assertThat(numbers).hasSameSizeAs(MyntraContract.ENTRIES);
        assertThat(numbers).contains(1, 2, 9, 12, 27, 28, 29, 30, 31, 32, 33, 34);
    }

    @Test
    void assignmentUpdateIsUnavailableAndOthersAreClassifiedAsAssigned() {
        Entry assignment = MyntraContract.ENTRIES.stream().filter(e -> e.number() == 27).findFirst().orElseThrow();
        assertThat(assignment.classification()).isEqualTo(Classification.NOT_AVAILABLE);

        assertThat(byNumber(7).classification()).isEqualTo(Classification.OPTIONAL);
        assertThat(byNumber(8).classification()).isEqualTo(Classification.OPTIONAL);
        assertThat(byNumber(9).classification()).isEqualTo(Classification.MOCKIFY_ONLY);
        assertThat(byNumber(9).responseShape()).isEqualTo(MyntraContract.Shape.PARTIAL);
        assertThat(byNumber(1).classification()).isEqualTo(Classification.CORE);
        for (int n : new int[] {19, 20, 21, 22, 23, 24, 28, 29, 30, 31}) {
            assertThat(byNumber(n).classification()).as("entry %d", n).isEqualTo(Classification.MOCKIFY_ONLY);
        }
    }

    @Test
    void everySimulatorPathIsUnderStorefrontMock() {
        MyntraContract.ENTRIES.stream()
                .filter(e -> e.classification() == Classification.MOCKIFY_ONLY || e.classification() == Classification.NOT_AVAILABLE)
                .forEach(e -> assertThat(e.path()).startsWith("/storefront/v4/mock/"));
    }

    private Entry byNumber(int number) {
        return MyntraContract.ENTRIES.stream().filter(e -> e.number() == number).findFirst().orElseThrow();
    }
}
