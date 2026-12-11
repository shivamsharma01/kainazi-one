package com.kainazi.one.marketplace.myntra;

import java.nio.charset.StandardCharsets;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Raw upstream response. Bodies are never logged. Parsing is schema-agnostic and best-effort. */
public record MyntraResponse(int statusCode, byte[] body, String contentType) {

    public boolean isSuccess() {
        return statusCode >= 200 && statusCode < 300;
    }

    public String text() {
        return body == null ? "" : new String(body, StandardCharsets.UTF_8);
    }

    /** Parsed JSON body, or null when empty / not JSON. */
    public JsonNode json(ObjectMapper mapper) {
        if (body == null || body.length == 0) {
            return null;
        }
        String text = text().trim();
        if (text.isEmpty() || !(text.startsWith("{") || text.startsWith("["))) {
            return null;
        }
        try {
            return mapper.readTree(text);
        } catch (JacksonException ex) {
            return null;
        }
    }

    /** Single-line, length-limited snippet for error messages. */
    public String snippet(int max) {
        String text = text().replaceAll("[\\r\\n\\t]+", " ").trim();
        return text.length() > max ? text.substring(0, max) : text;
    }
}
