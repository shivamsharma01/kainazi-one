package com.kainazi.one.web;

import org.springframework.data.domain.Sort;

/**
 * Deterministic list sorting: primary property plus {@code id} as a unique tie-breaker so equal
 * timestamps cannot shuffle rows across pages.
 */
public final class PageSorts {

    private PageSorts() {}

    public static Sort desc(String property) {
        return Sort.by(Sort.Order.desc(property), Sort.Order.asc("id"));
    }

    public static Sort asc(String property) {
        return Sort.by(Sort.Order.asc(property), Sort.Order.asc("id"));
    }

    public static Sort by(Sort.Direction direction, String property) {
        Sort.Order primary = direction == Sort.Direction.ASC ? Sort.Order.asc(property) : Sort.Order.desc(property);
        return Sort.by(primary, Sort.Order.asc("id"));
    }
}
