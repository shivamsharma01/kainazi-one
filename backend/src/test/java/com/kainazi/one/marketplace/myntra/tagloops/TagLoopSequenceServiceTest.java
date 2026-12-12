package com.kainazi.one.marketplace.myntra.tagloops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kainazi.one.web.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

class TagLoopSequenceServiceTest {

    private final TagLoopSequenceService service = new TagLoopSequenceService();

    @Test
    void proposesPaddedPrefixedSequence() {
        List<TagLoopSequenceService.ProposedAssignment> values = service.propose("MP00010", 3);
        assertThat(values).extracting(TagLoopSequenceService.ProposedAssignment::value)
                .containsExactly("MP00010", "MP00011", "MP00012");
    }

    @Test
    void proposesPlainIntegerSequence() {
        assertThat(service.propose("7", 2))
                .extracting(TagLoopSequenceService.ProposedAssignment::value)
                .containsExactly("7", "8");
    }

    @Test
    void rejectsBlankStart() {
        assertThatThrownBy(() -> service.propose("  ", 1)).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsNonIncrementableStart() {
        assertThatThrownBy(() -> service.propose("TAG-ONLY", 1)).isInstanceOf(ApiException.class);
    }

    @Test
    void continuityWarningsDetectGapsAndDuplicates() {
        assertThat(service.continuityWarnings(List.of("MP1", "MP2", "MP4"))).isNotEmpty();
        assertThat(service.continuityWarnings(List.of("MP1", "MP1"))).anyMatch(w -> w.contains("Duplicate"));
    }
}
