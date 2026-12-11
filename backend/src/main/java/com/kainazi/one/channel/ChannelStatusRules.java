package com.kainazi.one.channel;

import com.kainazi.one.web.ApiException;

public final class ChannelStatusRules {

    private ChannelStatusRules() {
    }

    public static void requireAdministrativeStatus(ChannelConnectionStatus status) {
        if (status != ChannelConnectionStatus.ACTIVE && status != ChannelConnectionStatus.INACTIVE) {
            throw new ApiException(400, "Status must be ACTIVE or INACTIVE");
        }
    }
}
