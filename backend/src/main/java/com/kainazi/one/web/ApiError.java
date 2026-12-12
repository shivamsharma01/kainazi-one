package com.kainazi.one.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Stable API error body. {@code error} remains the human-readable message for existing clients;
 * {@code code} is the machine-readable identifier.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        String error,
        int status,
        String code,
        List<ApiFieldError> fieldErrors,
        String requestId) {

    public ApiError(String error, int status) {
        this(error, status, ApiErrorCodes.fromStatus(status), null, null);
    }

    public ApiError(String error, int status, String code) {
        this(error, status, code == null || code.isBlank() ? ApiErrorCodes.fromStatus(status) : code, null, null);
    }

    public ApiError withRequestId(String requestId) {
        return new ApiError(error, status, code, fieldErrors, requestId);
    }
}
