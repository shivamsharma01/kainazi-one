package com.kainazi.one.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

class RefreshCookiesTest {

    @Test
    void localIssueUsesHttpOnlyLaxPathWithoutSecure() {
        ResponseCookie cookie = RefreshCookies.issue("raw-token", Duration.ofDays(7), false);
        assertEquals(RefreshCookies.NAME, cookie.getName());
        assertTrue(cookie.isHttpOnly());
        assertFalse(cookie.isSecure());
        assertEquals(RefreshCookies.SAME_SITE, cookie.getSameSite());
        assertEquals(RefreshCookies.PATH, cookie.getPath());
        assertEquals(Duration.ofDays(7).getSeconds(), cookie.getMaxAge().getSeconds());
    }

    @Test
    void productionIssueEnablesSecureAndClearMatchesAttributes() {
        ResponseCookie issued = RefreshCookies.issue("raw-token", Duration.ofDays(7), true);
        assertTrue(issued.isSecure());
        assertTrue(issued.isHttpOnly());
        assertEquals(RefreshCookies.PATH, issued.getPath());
        assertEquals(RefreshCookies.SAME_SITE, issued.getSameSite());

        ResponseCookie cleared = RefreshCookies.clear(true);
        assertTrue(cleared.isSecure());
        assertTrue(cleared.isHttpOnly());
        assertEquals(RefreshCookies.PATH, cleared.getPath());
        assertEquals(RefreshCookies.SAME_SITE, cleared.getSameSite());
        assertEquals(0, cleared.getMaxAge().getSeconds());
    }
}
