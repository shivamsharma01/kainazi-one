package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionRepository;
import com.kainazi.one.channel.ChannelConnectionStatus;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceInboundEvent;
import com.kainazi.one.marketplace.MarketplaceInboundEventService;
import com.kainazi.one.shipping.CredentialCipher;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Myntra callback intake. Callback body schemas are not in the workbook, so this authenticates the
 * caller, stores the raw body, and classifies the inbound event as unsupported ({@code IGNORED}).
 * It never derives an order, SKU, cancellation, shipment or return from the payload.
 */
@Service
public class MyntraCallbackService {

    private static final String UNAUTHORIZED = "Callback authentication failed";

    private final ChannelConnectionRepository connections;
    private final CredentialCipher cipher;
    private final ObjectMapper mapper;
    private final MarketplaceInboundEventService inboundEvents;
    private final MyntraCallbackPayloadRepository payloads;
    private final MyntraProperties properties;

    public MyntraCallbackService(
            ChannelConnectionRepository connections,
            CredentialCipher cipher,
            ObjectMapper mapper,
            MarketplaceInboundEventService inboundEvents,
            MyntraCallbackPayloadRepository payloads,
            MyntraProperties properties) {
        this.connections = connections;
        this.cipher = cipher;
        this.mapper = mapper;
        this.inboundEvents = inboundEvents;
        this.payloads = payloads;
        this.properties = properties;
    }

    public int maxBytes() {
        return properties.getMaxCallbackBytes();
    }

    /**
     * Resolves the connection (and therefore the tenant) and verifies x-api-key. Unknown, non-Myntra, inactive and
     * unauthenticated callers all get the same 401 so connection ids cannot be probed.
     * A configured callback API key is always required.
     */
    @Transactional(readOnly = true)
    public ChannelConnection authenticate(UUID connectionId, String presentedApiKey) {
        ChannelConnection connection = connections
                .findById(connectionId)
                .filter(c -> c.getChannelType() == ChannelType.MYNTRA)
                .filter(c -> c.getStatus() == ChannelConnectionStatus.ACTIVE)
                .filter(ChannelConnection::isCredentialsConfigured)
                .orElseThrow(() -> new ApiException(401, UNAUTHORIZED));
        MyntraCredentials credentials;
        try {
            credentials = MyntraCredentials.parse(mapper, cipher.decrypt(connection.getCredentialsCiphertext()));
        } catch (RuntimeException ex) {
            throw new ApiException(401, UNAUTHORIZED);
        }
        if (!MyntraCallbackAuth.isAuthorized(credentials, presentedApiKey)) {
            throw new ApiException(401, UNAUTHORIZED);
        }
        return connection;
    }

    public MyntraDtos.CallbackAck capture(ChannelConnection connection, String contentType, byte[] body) {
        if (body == null || body.length == 0) {
            throw new ApiException(400, "Callback body is empty");
        }
        String raw = new String(body, StandardCharsets.UTF_8);
        MarketplaceInboundEvent event =
                inboundEvents.captureRaw(connection, MyntraMarketplaceAdapter.RAW_CALLBACK_EVENT_TYPE, raw);
        boolean duplicate = persistPayload(connection, event.getId(), contentType, raw, body.length);
        return new MyntraDtos.CallbackAck(event.getId(), duplicate ? "DUPLICATE" : "RECEIVED");
    }

    @Transactional
    protected boolean persistPayload(
            ChannelConnection connection, UUID eventId, String contentType, String raw, int byteSize) {
        if (payloads.findByInboundEventIdAndTenantId(eventId, connection.getTenantId()).isPresent()) {
            return true;
        }
        try {
            payloads.save(new MyntraCallbackPayload(
                    eventId,
                    connection.getTenantId(),
                    connection.getId(),
                    contentType == null
                            ? null
                            : (contentType.length() > 120 ? contentType.substring(0, 120) : contentType),
                    raw,
                    byteSize,
                    Instant.now()));
            return false;
        } catch (DataIntegrityViolationException ex) {
            return true;
        }
    }

    /** Authenticated (JWT) read of the full raw body of a captured callback, tenant scoped. */
    @Transactional(readOnly = true)
    public String rawBody(UUID eventId) {
        return payloads
                .findByInboundEventIdAndTenantId(eventId, TenantContext.tenantId())
                .map(MyntraCallbackPayload::getRawBody)
                .orElseThrow(() -> new ApiException(404, "Callback payload not found"));
    }
}
