package com.kainazi.one.marketplace.myntra;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Test double for the persistence port; counts token saves. */
final class InMemoryMyntraCredentialStore implements MyntraCredentialStore {

    private final ConcurrentHashMap<UUID, MyntraCredentials> byConnection = new ConcurrentHashMap<>();
    final AtomicInteger saves = new AtomicInteger();

    void put(MyntraCredentials credentials) {
        byConnection.put(credentials.connectionId(), credentials);
    }

    MyntraCredentials get(UUID connectionId) {
        return byConnection.get(connectionId);
    }

    @Override
    public MyntraCredentials load(UUID tenantId, UUID connectionId) {
        MyntraCredentials credentials = byConnection.get(connectionId);
        return credentials != null && tenantId.equals(credentials.tenantId()) ? credentials : null;
    }

    @Override
    public void saveTokens(UUID tenantId, UUID connectionId, String accessToken, String refreshToken, Instant expiresAt) {
        byConnection.computeIfPresent(connectionId, (id, c) -> c.withTokens(accessToken, refreshToken, expiresAt));
        saves.incrementAndGet();
    }
}
