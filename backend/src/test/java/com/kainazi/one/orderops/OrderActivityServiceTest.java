package com.kainazi.one.orderops;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class OrderActivityServiceTest {

    @Test
    void sanitizeEscapesControlCharactersAndQuotes() {
        String json = OrderActivityService.sanitize(Map.of(
                "reason", "line1\nline2\t\"quoted\"\\slash",
                "batchId", "b1"));
        assertThat(json).contains("\\n");
        assertThat(json).contains("\\t");
        assertThat(json).contains("\\\"");
        assertThat(json).contains("\\\\");
        assertThat(json).contains("\"batchId\":\"b1\"");
        assertThat(OrderActivityService.escape("\u0001")).isEqualTo("\\u0001");
    }

    @Test
    void sanitizeDropsSensitiveKeys() {
        String json = OrderActivityService.sanitize(Map.of(
                "token", "secret-value",
                "batchId", "ok"));
        assertThat(json).isEqualTo("{\"batchId\":\"ok\"}");
    }
}
