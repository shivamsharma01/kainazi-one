package com.kainazi.one.marketplace.myntra;

import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.MAPPER;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MyntraTokenParserTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private MyntraTokenParser.Parsed parse(String json) {
        return MyntraTokenParser.parse(MAPPER.readTree(json), NOW);
    }

    @Test
    void extractsSnakeCaseFieldsAndExpiry() {
        MyntraTokenParser.Parsed parsed =
                parse("{\"access_token\":\"a1\",\"refresh_token\":\"r1\",\"expires_in\":3600}");

        assertThat(parsed.accessToken()).isEqualTo("a1");
        assertThat(parsed.refreshToken()).isEqualTo("r1");
        assertThat(parsed.expiresAt()).isEqualTo(NOW.plusSeconds(3600));
    }

    @Test
    void extractsCamelCaseAndPlainTokenAliases() {
        assertThat(parse("{\"accessToken\":\"a2\",\"refreshToken\":\"r2\",\"expiresIn\":\"60\"}").expiresAt())
                .isEqualTo(NOW.plusSeconds(60));
        assertThat(parse("{\"token\":\"a3\"}").accessToken()).isEqualTo("a3");
    }

    @Test
    void looksOneLevelIntoNestedObjects() {
        MyntraTokenParser.Parsed parsed = parse("{\"status\":\"ok\",\"data\":{\"access_token\":\"nested\"}}");

        assertThat(parsed.accessToken()).isEqualTo("nested");
        assertThat(parsed.refreshToken()).isNull();
        assertThat(parsed.expiresAt()).isNull();
    }

    @Test
    void returnsNullWhenNoRecognizableToken() {
        assertThat(parse("{\"message\":\"hello\"}")).isNull();
        assertThat(MyntraTokenParser.parse(null, NOW)).isNull();
        assertThat(parse("[\"a\"]")).isNull();
    }
}
