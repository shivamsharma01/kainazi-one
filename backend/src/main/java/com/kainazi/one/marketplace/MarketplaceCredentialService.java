package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelAuthStatus;
import com.kainazi.one.channel.ChannelAuthType;
import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapter;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapterRegistry;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.AuthResult;
import com.kainazi.one.shipping.CredentialCipher;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceCredentialService {

    private final ChannelConnectionService channels;
    private final CredentialCipher cipher;
    private final MarketplaceAdapterRegistry adapters;
    private final java.util.List<MarketplaceCredentialEnricher> enrichers;

    public MarketplaceCredentialService(
            ChannelConnectionService channels,
            CredentialCipher cipher,
            MarketplaceAdapterRegistry adapters,
            java.util.List<MarketplaceCredentialEnricher> enrichers) {
        this.channels = channels;
        this.cipher = cipher;
        this.adapters = adapters;
        this.enrichers = enrichers;
    }

    @Transactional
    public ChannelDtos.ChannelResponse upsertCredentials(
            java.util.UUID connectionId, MarketplaceDtos.UpsertCredentialsRequest request) {
        ChannelConnection connection = channels.requireOwnedEntity(connectionId);
        if (request.authType() == ChannelAuthType.NONE) {
            throw new ApiException(400, "Auth type NONE cannot store credentials");
        }
        Instant now = Instant.now();
        String ciphertext = cipher.encrypt(request.credentialsJson().trim());
        connection.applyCredentials(
                request.authType(),
                ciphertext,
                request.tokenExpiresAt(),
                request.integrationVersion(),
                now);
        return channels.get(channels.save(connection).getId());
    }

    @Transactional(readOnly = true)
    public String decryptCredentials(ChannelConnection connection) {
        String json = cipher.decrypt(connection.getCredentialsCiphertext());
        if (json == null) {
            return null;
        }
        for (MarketplaceCredentialEnricher enricher : enrichers) {
            if (enricher.supports(connection)) {
                json = enricher.enrich(connection, json);
            }
        }
        return json;
    }

    @Transactional
    public ChannelDtos.ChannelResponse authenticate(java.util.UUID connectionId) {
        ChannelConnection connection = channels.requireOwnedEntity(connectionId);
        if (!connection.isCredentialsConfigured()) {
            throw new ApiException(409, "Credentials are not configured for this connection");
        }
        MarketplaceAdapter adapter = adapters.require(connection.getChannelType());
        AuthResult result = adapter.authenticate(decryptCredentials(connection));
        Instant now = Instant.now();
        if (result.success()) {
            connection.markAuthSuccess(
                    result.tokenExpiresAt(),
                    connection.getIntegrationVersion() == null
                            ? adapter.integrationVersion()
                            : connection.getIntegrationVersion(),
                    now);
        } else {
            connection.markAuthHealth(ChannelAuthStatus.INVALID, now);
            channels.save(connection);
            throw new ApiException(
                    502, result.errorMessage() == null ? "Marketplace authentication failed" : result.errorMessage());
        }
        return channels.get(channels.save(connection).getId());
    }
}
