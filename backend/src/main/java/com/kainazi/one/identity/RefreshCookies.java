package com.kainazi.one.identity;

import java.time.Duration;
import org.springframework.http.ResponseCookie;

public final class RefreshCookies {

    public static final String NAME = "kainazi_refresh";
    public static final String PATH = "/api/auth";
    public static final String SAME_SITE = "Lax";

    private RefreshCookies() {
    }

    public static ResponseCookie issue(String rawToken, Duration ttl, boolean secure) {
        return ResponseCookie.from(NAME, rawToken)
                .httpOnly(true)
                .secure(secure)
                .sameSite(SAME_SITE)
                .path(PATH)
                .maxAge(ttl)
                .build();
    }

    public static ResponseCookie clear(boolean secure) {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite(SAME_SITE)
                .path(PATH)
                .maxAge(0)
                .build();
    }
}
