package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;

/**
 * Lets a marketplace adapter receive connection context alongside the decrypted credential JSON,
 * because {@link com.kainazi.one.marketplace.adapter.MarketplaceAdapter} methods only take a credentials string.
 * Enrichment happens after decryption and is never persisted.
 */
public interface MarketplaceCredentialEnricher {

    boolean supports(ChannelConnection connection);

    String enrich(ChannelConnection connection, String decryptedCredentialsJson);
}
