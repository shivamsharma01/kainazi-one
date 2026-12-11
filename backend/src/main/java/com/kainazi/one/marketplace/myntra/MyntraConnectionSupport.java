package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelAuthStatus;
import com.kainazi.one.channel.ChannelConnectionRepository;
import com.kainazi.one.channel.ChannelSyncHealth;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Updates channel_connections health on a freshly loaded entity. Callers hold detached connection copies whose
 * credential ciphertext may already be stale (tokens rotate independently), so they must never save those copies.
 */
@Component
public class MyntraConnectionSupport {

    private final ChannelConnectionRepository connections;

    public MyntraConnectionSupport(ChannelConnectionRepository connections) {
        this.connections = connections;
    }

    @Transactional
    public void markSync(UUID tenantId, UUID connectionId, ChannelSyncHealth health) {
        connections.findByIdAndTenantId(connectionId, tenantId).ifPresent(connection -> {
            connection.markSync(health, Instant.now());
            connections.save(connection);
        });
    }

    @Transactional
    public void markAuth(UUID tenantId, UUID connectionId, boolean success, Instant tokenExpiresAt) {
        connections.findByIdAndTenantId(connectionId, tenantId).ifPresent(connection -> {
            Instant now = Instant.now();
            if (success) {
                connection.markAuthSuccess(tokenExpiresAt, MyntraMarketplaceAdapter.INTEGRATION_VERSION, now);
            } else {
                connection.markAuthHealth(ChannelAuthStatus.INVALID, now);
            }
            connections.save(connection);
        });
    }
}
