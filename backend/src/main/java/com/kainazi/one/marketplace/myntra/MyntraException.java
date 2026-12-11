package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.web.ApiException;

/**
 * Myntra integration failure. The message is always {@code CODE: detail}; details never contain secrets or tokens.
 */
public class MyntraException extends ApiException {

    public static final String PRODUCTION_CONFIGURATION_REQUIRED = "PRODUCTION_CONFIGURATION_REQUIRED";
    public static final String SIMULATOR_NOT_ALLOWED_IN_PRODUCTION = "SIMULATOR_NOT_ALLOWED_IN_PRODUCTION";
    public static final String CREDENTIALS_INVALID = "MYNTRA_CREDENTIALS_INVALID";
    public static final String CONNECTION_CONTEXT_MISSING = "MYNTRA_CONNECTION_CONTEXT_MISSING";
    public static final String AUTH_FAILED = "MYNTRA_AUTH_FAILED";
    public static final String AUTH_REJECTED = "MYNTRA_AUTH_REJECTED";
    public static final String RATE_LIMITED = "MYNTRA_RATE_LIMITED";
    public static final String RATE_LIMITED_UPSTREAM = "MYNTRA_RATE_LIMITED_UPSTREAM";
    public static final String UPSTREAM_ERROR = "MYNTRA_UPSTREAM_ERROR";
    public static final String REQUEST_REJECTED = "MYNTRA_REQUEST_REJECTED";
    public static final String UNREACHABLE = "MYNTRA_UNREACHABLE";
    public static final String INVALID_REQUEST = "MYNTRA_INVALID_REQUEST";
    public static final String CAPABILITY_UNAVAILABLE = "MYNTRA_CAPABILITY_UNAVAILABLE";
    public static final String MAPPING_BLOCKED = "MYNTRA_MAPPING_BLOCKED";

    private final String code;

    public MyntraException(int status, String code, String detail) {
        super(status, code + ": " + detail);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public boolean isRetryable() {
        return getStatus() >= 500 || getStatus() == 429;
    }

    public static MyntraException productionConfigurationRequired(String detail) {
        return new MyntraException(409, PRODUCTION_CONFIGURATION_REQUIRED, detail);
    }

    public static MyntraException simulatorBlocked() {
        return new MyntraException(
                403,
                SIMULATOR_NOT_ALLOWED_IN_PRODUCTION,
                "Mockify simulator endpoints are refused for PRODUCTION connections");
    }

    public static MyntraException invalid(String detail) {
        return new MyntraException(400, INVALID_REQUEST, detail);
    }

    /** Maps an upstream non-2xx status to our error surface. {@code snippet} must already be redacted. */
    public static MyntraException fromUpstream(int upstreamStatus, String operation, String snippet) {
        String suffix = (snippet == null || snippet.isBlank()) ? "" : " - " + snippet;
        String detail = operation + " returned HTTP " + upstreamStatus + suffix;
        if (upstreamStatus == 401 || upstreamStatus == 403) {
            return new MyntraException(502, AUTH_REJECTED, detail);
        }
        if (upstreamStatus == 429) {
            return new MyntraException(429, RATE_LIMITED_UPSTREAM, detail);
        }
        if (upstreamStatus >= 500) {
            return new MyntraException(502, UPSTREAM_ERROR, detail);
        }
        return new MyntraException(422, REQUEST_REJECTED, detail);
    }
}
