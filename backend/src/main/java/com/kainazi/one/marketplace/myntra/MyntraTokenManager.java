package com.kainazi.one.marketplace.myntra;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Obtains, refreshes and persists Myntra tokens. All refresh/generate work for a connection is serialized on one
 * monitor per connection id and re-reads the committed credentials inside it, so concurrent callers never both
 * refresh (and never overwrite each other's rotated refresh token).
 *
 * <p>Tokens are never logged or placed in exception messages.
 */
@Component
public class MyntraTokenManager {

    public record TokenResult(boolean success, Instant expiresAt, String errorCode, String errorMessage) {

        static TokenResult ok(Instant expiresAt) {
            return new TokenResult(true, expiresAt, null, null);
        }

        static TokenResult failed(String code, String message) {
            return new TokenResult(false, null, code, message);
        }
    }

    private final MyntraRequestFactory factory;
    private final MyntraHttpTransport transport;
    private final MyntraCredentialStore store;
    private final ObjectMapper mapper;
    private final MyntraProperties properties;
    private final Clock clock;
    private final ConcurrentMap<UUID, Object> locks = new ConcurrentHashMap<>();

    @Autowired
    public MyntraTokenManager(
            MyntraRequestFactory factory,
            MyntraHttpTransport transport,
            MyntraCredentialStore store,
            ObjectMapper mapper,
            MyntraProperties properties) {
        this(factory, transport, store, mapper, properties, Clock.systemUTC());
    }

    public MyntraTokenManager(
            MyntraRequestFactory factory,
            MyntraHttpTransport transport,
            MyntraCredentialStore store,
            ObjectMapper mapper,
            MyntraProperties properties,
            Clock clock) {
        this.factory = factory;
        this.transport = transport;
        this.store = store;
        this.mapper = mapper;
        this.properties = properties;
        this.clock = clock;
    }

    /** A usable access token: the stored one while valid, else refreshed (or newly generated) under the lock. */
    public String accessToken(MyntraCredentials supplied) {
        if (isUsable(supplied)) {
            return supplied.accessToken();
        }
        UUID id = requireContext(supplied);
        synchronized (lockFor(id)) {
            MyntraCredentials latest = reload(supplied);
            if (isUsable(latest)) {
                return latest.accessToken();
            }
            return renew(latest, false);
        }
    }

    /** Called after Myntra answered 401 for {@code rejectedToken}; returns a different, fresh token. */
    public String refreshAfterUnauthorized(MyntraCredentials supplied, String rejectedToken) {
        UUID id = requireContext(supplied);
        synchronized (lockFor(id)) {
            MyntraCredentials latest = reload(supplied);
            if (latest.accessToken() != null
                    && !latest.accessToken().equals(rejectedToken)
                    && isUsable(latest)) {
                return latest.accessToken(); // another thread already rotated it
            }
            return renew(latest, false);
        }
    }

    /** Explicit authenticate: always generates a brand-new token from the partner key. */
    public TokenResult generate(MyntraCredentials supplied) {
        UUID id = requireContext(supplied);
        synchronized (lockFor(id)) {
            MyntraCredentials latest = reload(supplied);
            try {
                return TokenResult.ok(acquire(latest, true).expiresAt());
            } catch (MyntraException ex) {
                return TokenResult.failed(ex.getCode(), ex.getMessage());
            }
        }
    }

    /** Explicit refresh via the stored refresh token, falling back to generation when it fails or is absent. */
    public TokenResult refresh(MyntraCredentials supplied) {
        UUID id = requireContext(supplied);
        synchronized (lockFor(id)) {
            MyntraCredentials latest = reload(supplied);
            try {
                return TokenResult.ok(acquire(latest, false).expiresAt());
            } catch (MyntraException ex) {
                return TokenResult.failed(ex.getCode(), ex.getMessage());
            }
        }
    }

    private String renew(MyntraCredentials latest, boolean forceGenerate) {
        return acquire(latest, forceGenerate).accessToken();
    }

    /** Must be called holding the connection lock. */
    private MyntraTokenParser.Parsed acquire(MyntraCredentials latest, boolean forceGenerate) {
        String rateKey = latest.connectionId().toString();
        MyntraTokenParser.Parsed parsed = null;
        if (!forceGenerate && latest.refreshToken() != null && !latest.refreshToken().isBlank()) {
            parsed = call(rateKey, factory.refreshToken(latest), latest, "refresh_token");
        }
        if (parsed == null) {
            parsed = call(rateKey, factory.generateToken(latest), latest, "generate_token");
            if (parsed == null) {
                throw new MyntraException(
                        502,
                        MyntraException.AUTH_FAILED,
                        "Myntra token response did not contain a recognizable access token (response schema is unverified)");
            }
        }
        String refreshToStore = parsed.refreshToken() != null ? parsed.refreshToken() : latest.refreshToken();
        store.saveTokens(latest.tenantId(), latest.connectionId(), parsed.accessToken(), refreshToStore, parsed.expiresAt());
        return new MyntraTokenParser.Parsed(parsed.accessToken(), refreshToStore, parsed.expiresAt());
    }

    /** Returns parsed tokens, or null if the call succeeded HTTP-wise but nothing parseable came back / non-2xx. */
    private MyntraTokenParser.Parsed call(String rateKey, MyntraRequest request, MyntraCredentials creds, String op) {
        MyntraResponse response = transport.send(rateKey, request);
        if (!response.isSuccess()) {
            if (op.equals("refresh_token")) {
                return null; // fall back to generate_token
            }
            throw MyntraException.fromUpstream(
                    response.statusCode(), op, MyntraRedactor.redact(response.snippet(200), creds));
        }
        return MyntraTokenParser.parse(response.json(mapper), Instant.now(clock));
    }

    private boolean isUsable(MyntraCredentials credentials) {
        if (credentials == null || credentials.accessToken() == null || credentials.accessToken().isBlank()) {
            return false;
        }
        Instant expiresAt = credentials.tokenExpiresAt();
        return expiresAt == null || expiresAt.isAfter(Instant.now(clock).plus(properties.getTokenRefreshSkew()));
    }

    private MyntraCredentials reload(MyntraCredentials supplied) {
        MyntraCredentials latest = store.load(supplied.tenantId(), supplied.connectionId());
        if (latest == null) {
            throw new MyntraException(
                    404, MyntraException.CONNECTION_CONTEXT_MISSING, "Myntra connection credentials are no longer available");
        }
        return latest;
    }

    private UUID requireContext(MyntraCredentials credentials) {
        if (credentials.connectionId() == null || credentials.tenantId() == null) {
            throw new MyntraException(
                    500,
                    MyntraException.CONNECTION_CONTEXT_MISSING,
                    "Myntra credentials were not loaded with connection context");
        }
        return credentials.connectionId();
    }

    private Object lockFor(UUID connectionId) {
        return locks.computeIfAbsent(connectionId, id -> new Object());
    }
}
