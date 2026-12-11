package com.kainazi.one.identity;

import java.time.Duration;
import org.springframework.http.ResponseCookie;

public final class RefreshCookies {

    public static final String NAME = "kainazi_refresh";

    private RefreshCookies() {
    }

    public static ResponseCookie issue(String rawToken, Duration ttl) {
        return ResponseCookie.from(NAME, rawToken)
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(ttl)
                .build();
    }

    public static ResponseCookie clear() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(0)
                .build();
    }
}
