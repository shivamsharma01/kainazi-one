package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelSyncHealth;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Updates channel_connections health via the channel module. Callers hold detached connection copies whose
 * credential ciphertext may already be stale (tokens rotate independently), so they must never save those copies.
 */
@Component
public class MyntraConnectionSupport {

    private final ChannelConnectionService channels;

    public MyntraConnectionSupport(ChannelConnectionService channels) {
        this.channels = channels;
    }

    public void markSync(UUID tenantId, UUID connectionId, ChannelSyncHealth health) {
        channels.markSync(tenantId, connectionId, health);
    }

    public void markAuth(UUID tenantId, UUID connectionId, boolean success, Instant tokenExpiresAt) {
        channels.markAuth(tenantId, connectionId, success, tokenExpiresAt, MyntraMarketplaceAdapter.INTEGRATION_VERSION);
    }
}
