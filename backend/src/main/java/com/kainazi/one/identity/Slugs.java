package com.kainazi.one.identity;

import java.util.Locale;
import java.util.function.Predicate;

public final class Slugs {

    private Slugs() {
    }

    public static String fromName(String name) {
        String normalized = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        String slug = normalized.replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (slug.isBlank()) {
            return "company";
        }
        if (slug.length() > 120) {
            slug = slug.substring(0, 120).replaceAll("-$", "");
        }
        return slug;
    }

    public static String unique(String base, Predicate<String> exists) {
        if (!exists.test(base)) {
            return base;
        }
        int suffix = 2;
        while (exists.test(base + "-" + suffix)) {
            suffix++;
        }
        return base + "-" + suffix;
    }
}
