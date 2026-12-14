package com.kainazi.one.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TextInputsTest {

    @Test
    void blankToNullTrims() {
        assertThat(TextInputs.blankToNull(null)).isNull();
        assertThat(TextInputs.blankToNull("  ")).isNull();
        assertThat(TextInputs.blankToNull(" ok ")).isEqualTo("ok");
    }

    @Test
    void requireTextRejectsBlank() {
        assertThat(TextInputs.requireText("x", "msg")).isEqualTo("x");
        assertThatThrownBy(() -> TextInputs.requireText("  ", "Name required"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Name required");
    }

    @Test
    void requirePageBounds() {
        PageRequests.requirePage(0, 20);
        assertThatThrownBy(() -> PageRequests.requirePage(-1, 20)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PageRequests.requirePage(0, 0)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PageRequests.requirePage(0, 101)).isInstanceOf(ApiException.class);
    }
}
