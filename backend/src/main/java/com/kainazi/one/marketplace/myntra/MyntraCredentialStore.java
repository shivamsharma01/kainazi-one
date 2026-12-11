package com.kainazi.one.marketplace.myntra;

import java.time.Instant;
import java.util.UUID;

/** Persistence port for token rotation. Reads must be fresh (not served from a caller's open transaction). */
public interface MyntraCredentialStore {

    /** Latest committed credentials, or null when the connection does not exist for that tenant. */
    MyntraCredentials load(UUID tenantId, UUID connectionId);

    /** Persists rotated tokens (and only tokens) into the encrypted credentials; commits independently. */
    void saveTokens(UUID tenantId, UUID connectionId, String accessToken, String refreshToken, Instant expiresAt);
}
