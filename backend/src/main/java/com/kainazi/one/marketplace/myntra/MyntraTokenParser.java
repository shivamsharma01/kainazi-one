package com.kainazi.one.marketplace.myntra;

import java.time.Duration;
import java.time.Instant;
import tools.jackson.databind.JsonNode;

/**
 * Best-effort token extraction. The workbook leaves the token response schema BLANK, so this is an UNVERIFIED
 * parse: it looks for access_token/accessToken/token, refresh_token/refreshToken and expires_in/expiresIn on the
 * root object, then on any directly nested object (e.g. {@code data}). If the real schema differs, authentication
 * fails with a clear TOKEN_PARSE error instead of storing garbage.
 */
final class MyntraTokenParser {

    record Parsed(String accessToken, String refreshToken, Instant expiresAt) {
    }

    private MyntraTokenParser() {
    }

    static Parsed parse(JsonNode body, Instant now) {
        if (body == null || !body.isObject()) {
            return null;
        }
        Parsed result = fromObject(body, now);
        if (result != null) {
            return result;
        }
        for (JsonNode child : body) {
            if (child.isObject()) {
                result = fromObject(child, now);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static Parsed fromObject(JsonNode node, Instant now) {
        String access = MyntraJson.text(node, "access_token", "accessToken", "token");
        if (access == null) {
            return null;
        }
        String refresh = MyntraJson.text(node, "refresh_token", "refreshToken");
        Long expiresIn = MyntraJson.number(node, "expires_in", "expiresIn");
        Instant expiresAt = expiresIn != null && expiresIn > 0 ? now.plus(Duration.ofSeconds(expiresIn)) : null;
        return new Parsed(access, refresh, expiresAt);
    }
}
