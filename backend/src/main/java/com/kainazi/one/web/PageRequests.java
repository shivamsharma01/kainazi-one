package com.kainazi.one.web;

/** Shared pagination bounds used by list endpoints. */
public final class PageRequests {

    private PageRequests() {}

    public static void requirePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
    }
}
