package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapter;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapterRegistry;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InboundEventEnvelope;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.marketplace.adapter.MockMarketplaceAdapter;
import com.kainazi.one.orderops.OrderExceptionService;
import com.kainazi.one.orderops.OrderExceptionType;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inbound marketplace events.
 *
 * <p>Lifecycle vocabulary:
 * <ul>
 *   <li><b>Received</b> — HTTP accepted and raw/sanitized payload persisted ({@link InboundEventStatus#RECEIVED}).</li>
 *   <li><b>Authenticated</b> — caller/connection ownership verified before persistence (JWT or callback auth).</li>
 *   <li><b>Persisted</b> — durable row exists; survives failed processing.</li>
 *   <li><b>Processed</b> — supported handler completed ({@link InboundEventStatus#SUCCEEDED}).</li>
 *   <li><b>Unsupported</b> — authenticated and persisted but no verified mapping ({@link InboundEventStatus#IGNORED}).</li>
 *   <li><b>Failed</b> — processing threw; event retained for replay ({@link InboundEventStatus#FAILED}).</li>
 * </ul>
 */
@Service
public class MarketplaceInboundEventService {

    private final ChannelConnectionService channels;
    private final MarketplaceAdapterRegistry adapters;
    private final MarketplaceCredentialService credentials;
    private final MarketplaceInboundEventRepository events;
    private final MarketplaceInboundEventTx eventTx;
    private final MarketplaceOrderIngestionService ingestion;
    private final MarketplaceSyncService syncs;
    private final MockMarketplaceAdapter mockAdapter;
    private final OrderExceptionService exceptions;

    public MarketplaceInboundEventService(
            ChannelConnectionService channels,
            MarketplaceAdapterRegistry adapters,
            MarketplaceCredentialService credentials,
            MarketplaceInboundEventRepository events,
            MarketplaceInboundEventTx eventTx,
            MarketplaceOrderIngestionService ingestion,
            MarketplaceSyncService syncs,
            MockMarketplaceAdapter mockAdapter,
            @Lazy OrderExceptionService exceptions) {
        this.channels = channels;
        this.adapters = adapters;
        this.credentials = credentials;
        this.events = events;
        this.eventTx = eventTx;
        this.ingestion = ingestion;
        this.syncs = syncs;
        this.mockAdapter = mockAdapter;
        this.exceptions = exceptions;
    }

    @Transactional(readOnly = true)
    public MarketplaceDtos.InboundEventPageResponse list(UUID channelConnectionId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
        var pageable = org.springframework.data.domain.PageRequest.of(
                page, size, org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Direction.DESC, "receivedAt"));
        var result = channelConnectionId == null
                ? events.findByTenantIdOrderByReceivedAtDesc(TenantContext.tenantId(), pageable)
                : events.findByTenantIdAndChannelConnectionIdOrderByReceivedAtDesc(
                        TenantContext.tenantId(), channelConnectionId, pageable);
        return new MarketplaceDtos.InboundEventPageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public MarketplaceDtos.InboundEventResponse get(UUID id) {
        return toResponse(require(id));
    }

    /**
     * Authenticated MOCK event path. Tenant ownership comes from the JWT + owned connection id,
     * never from an untrusted payload tenant field.
     */
    public MarketplaceDtos.InboundEventResponse ingestMockEvent(
            UUID connectionId, MarketplaceDtos.MockInboundEventRequest request) {
        ChannelConnection connection = channels.requireActiveOwnedEntity(connectionId);
        if (connection.getChannelType() != com.kainazi.one.channel.ChannelType.MOCK) {
            throw new ApiException(400, "Mock inbound events require a MOCK channel connection");
        }
        InboundEventEnvelope envelope = mockAdapter.toEventEnvelope(connectionId, request);
        return processEnvelope(connection, envelope, null);
    }

    /** Event types ending with this suffix are durable raw captures with no defined processing/mapping. */
    public static final String RAW_EVENT_SUFFIX = "_RAW";

    /**
     * Durable raw capture for marketplaces whose callback schema is not (yet) a verified contract.
     * Works without a {@link TenantContext} (tenant comes from the already-authenticated connection),
     * leaves the event in RECEIVED and never triggers order import.
     */
    @Transactional
    public MarketplaceInboundEvent captureRaw(ChannelConnection connection, String eventType, String rawBody) {
        if (eventType == null || !eventType.endsWith(RAW_EVENT_SUFFIX)) {
            throw new IllegalArgumentException("Raw capture event types must end with " + RAW_EVENT_SUFFIX);
        }
        Instant now = Instant.now();
        String payloadDigest = digest(rawBody);
        // Stable external id from body digest enables safe duplicate detection without a verified event schema.
        String externalEventId = payloadDigest == null ? null : "raw:" + payloadDigest;
        if (externalEventId != null) {
            Optional<MarketplaceInboundEvent> existing = events.findByTenantIdAndChannelConnectionIdAndExternalEventId(
                    connection.getTenantId(), connection.getId(), externalEventId);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        return events.save(new MarketplaceInboundEvent(
                UUID.randomUUID(),
                connection.getTenantId(),
                connection.getId(),
                connection.getChannelType().name(),
                eventType,
                externalEventId,
                null,
                now,
                payloadDigest,
                truncatePayload(rawBody),
                now));
    }

    public MarketplaceDtos.InboundEventResponse replay(UUID eventId) {
        MarketplaceInboundEvent event = require(eventId);
        if (event.getEventType().endsWith(RAW_EVENT_SUFFIX)) {
            throw new ApiException(409, "Raw captured events have no processing mapping and cannot be replayed");
        }
        if (event.getProcessingStatus() != InboundEventStatus.FAILED
                && event.getProcessingStatus() != InboundEventStatus.RECEIVED
                && event.getProcessingStatus() != InboundEventStatus.IGNORED) {
            throw new ApiException(409, "Only failed, received, or ignored events can be replayed");
        }
        ChannelConnection connection = channels.requireActiveOwnedEntity(event.getChannelConnectionId());
        eventTx.markProcessing(event.getId());
        return processExisting(connection, event.getId());
    }

    private MarketplaceDtos.InboundEventResponse processEnvelope(
            ChannelConnection connection, InboundEventEnvelope envelope, String rawBody) {
        Instant now = Instant.now();
        if (envelope.externalEventId() != null) {
            Optional<MarketplaceInboundEvent> existing = events.findByTenantIdAndChannelConnectionIdAndExternalEventId(
                    TenantContext.tenantId(), connection.getId(), envelope.externalEventId());
            if (existing.isPresent()) {
                MarketplaceInboundEvent dup = existing.get();
                if (dup.getProcessingStatus() == InboundEventStatus.SUCCEEDED
                        || dup.getProcessingStatus() == InboundEventStatus.DUPLICATE) {
                    return toResponse(dup);
                }
                if (dup.getProcessingStatus() == InboundEventStatus.PROCESSING) {
                    throw new ApiException(409, "Event is already processing");
                }
                // FAILED / RECEIVED / IGNORED: reuse row for replay-style processing
                eventTx.markProcessing(dup.getId());
                return processExisting(connection, dup.getId());
            }
        }

        MarketplaceInboundEvent event = eventTx.saveNew(new MarketplaceInboundEvent(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                connection.getId(),
                envelope.marketplaceCode(),
                envelope.eventType(),
                envelope.externalEventId(),
                envelope.externalResourceId(),
                envelope.receivedAt() == null ? now : envelope.receivedAt(),
                digest(envelope.sanitizedPayload()),
                truncatePayload(envelope.sanitizedPayload()),
                now));
        eventTx.markProcessing(event.getId());
        return processExisting(connection, event.getId());
    }

    private MarketplaceDtos.InboundEventResponse processExisting(ChannelConnection connection, UUID eventId) {
        MarketplaceInboundEvent event = require(eventId);
        try {
            if ("ORDER_UPDATED".equalsIgnoreCase(event.getEventType())) {
                // No verified mapping from marketplace ORDER_UPDATED payloads to internal order transitions.
                eventTx.markIgnored(
                        eventId,
                        "ORDER_UPDATED is unsupported: no verified payload-to-order mapping; preserved for audit");
                return toResponse(require(eventId));
            }
            if ("ORDER_CREATED".equalsIgnoreCase(event.getEventType())) {
                if (event.getExternalResourceId() == null || event.getExternalResourceId().isBlank()) {
                    throw new ApiException(422, "ORDER events require externalResourceId");
                }
                String idempotencyKey =
                        "event-order:" + connection.getId() + ":" + event.getExternalResourceId();
                MarketplaceSyncOperation operation = syncs.begin(
                        connection,
                        SyncOperationType.ORDER_IMPORT,
                        SyncDirection.INBOUND,
                        idempotencyKey,
                        event.getId().toString());
                if (operation.getStatus() == SyncStatus.SUCCEEDED) {
                    eventTx.markSucceeded(eventId, operation.getId());
                    return toResponse(require(eventId));
                }
                syncs.complete(
                        operation,
                        attempt -> {
                            MarketplaceAdapter adapter = adapters.require(connection.getChannelType());
                            String creds = credentials.decryptCredentials(connection);
                            NormalizedOrder normalized =
                                    adapter.fetchOrderDetail(creds, event.getExternalResourceId());
                            return ingestion.ingestNormalized(connection, normalized);
                        },
                        o -> "Event imported order " + o.internalOrderNumber());
                eventTx.markSucceeded(eventId, operation.getId());
                return toResponse(require(eventId));
            }
            eventTx.markIgnored(eventId, "Unsupported event type: " + event.getEventType());
            return toResponse(require(eventId));
        } catch (RuntimeException ex) {
            eventTx.markFailed(eventId, ex.getMessage());
            exceptions.ensureOpenForSource(
                    OrderExceptionType.INVALID_PAYLOAD,
                    null,
                    connection.getId(),
                    "inbound:" + eventId,
                    "Inbound event " + event.getEventType() + " failed: " + sanitize(ex.getMessage()));
            throw ex;
        }
    }

    private MarketplaceInboundEvent require(UUID id) {
        return events.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Inbound event not found"));
    }

    private String digest(String payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((payload == null ? "" : payload).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            return null;
        }
    }

    private String truncatePayload(String payload) {
        if (payload == null) {
            return null;
        }
        return payload.length() > 4000 ? payload.substring(0, 4000) : payload;
    }

    private static String sanitize(String message) {
        if (message == null || message.isBlank()) {
            return "processing failed";
        }
        return message.length() > 200 ? message.substring(0, 200) : message;
    }

    private MarketplaceDtos.InboundEventResponse toResponse(MarketplaceInboundEvent event) {
        return new MarketplaceDtos.InboundEventResponse(
                event.getId(),
                event.getChannelConnectionId(),
                event.getMarketplaceCode(),
                event.getEventType(),
                event.getExternalEventId(),
                event.getExternalResourceId(),
                event.getReceivedAt(),
                event.getProcessingStatus(),
                event.getProcessingError(),
                event.getSyncOperationId(),
                event.getProcessedAt(),
                event.getCreatedAt());
    }
}
