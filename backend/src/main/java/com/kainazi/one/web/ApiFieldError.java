package com.kainazi.one.web;

/** Field-level validation detail. Never includes rejected values. */
public record ApiFieldError(String field, String message) {
}
