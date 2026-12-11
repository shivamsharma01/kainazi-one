package com.kainazi.one.marketplace.myntra;

import tools.jackson.databind.JsonNode;

/** Small helpers for flexible (schema-agnostic) JSON reads. */
final class MyntraJson {

    private MyntraJson() {
    }

    /** First non-blank scalar among the given field names on {@code node}, as text; otherwise null. */
    static String text(JsonNode node, String... names) {
        if (node == null || !node.isObject()) {
            return null;
        }
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && (value.isString() || value.isNumber())) {
                String text = value.asString();
                if (text != null && !text.isBlank()) {
                    return text.trim();
                }
            }
        }
        return null;
    }

    static Long number(JsonNode node, String... names) {
        String text = text(node, names);
        if (text == null) {
            return null;
        }
        try {
            return (long) Double.parseDouble(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** Depth-first search (bounded) for the first scalar under any of {@code names}. */
    static String findText(JsonNode node, int maxDepth, String... names) {
        if (node == null || maxDepth < 0) {
            return null;
        }
        String direct = text(node, names);
        if (direct != null) {
            return direct;
        }
        if (node.isObject()) {
            for (JsonNode child : node) {
                String nested = findText(child, maxDepth - 1, names);
                if (nested != null) {
                    return nested;
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                String nested = findText(child, maxDepth - 1, names);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }
}
