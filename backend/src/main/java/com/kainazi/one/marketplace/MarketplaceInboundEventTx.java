package com.kainazi.one.marketplace;

import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Independent commits for inbound event durability (survive processing failures). */
@Service
public class MarketplaceInboundEventTx {

    /** Stale PROCESSING rows may be recovered on explicit replay (no scheduler). */
    public static final Duration PROCESSING_STALE = Duration.ofMinutes(15);

    private final MarketplaceInboundEventRepository events;

    public MarketplaceInboundEventTx(MarketplaceInboundEventRepository events) {
        this.events = events;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MarketplaceInboundEvent saveNew(MarketplaceInboundEvent event) {
        return events.save(event);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProcessing(UUID eventId) {
        claimForProcessing(eventId, TenantContext.tenantId());
    }

    /**
     * Locks the row and marks it PROCESSING. Stale PROCESSING (updated_at older than
     * {@link #PROCESSING_STALE}) is recovered to FAILED then claimed. Unsupported, succeeded, and
     * live PROCESSING rows are rejected.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MarketplaceInboundEvent claimForProcessing(UUID eventId, UUID tenantId) {
        MarketplaceInboundEvent event = events
                .findByIdAndTenantIdForUpdate(eventId, tenantId)
                .orElseThrow(() -> new ApiException(404, "Inbound event not found"));
        Instant now = Instant.now();
        if (event.getEventType() != null && event.getEventType().endsWith(MarketplaceInboundEventService.RAW_EVENT_SUFFIX)) {
            throw new ApiException(409, "Raw captured events have no processing mapping and cannot be replayed");
        }
        InboundEventStatus status = event.getProcessingStatus();
        if (status == InboundEventStatus.SUCCEEDED || status == InboundEventStatus.DUPLICATE) {
            throw new ApiException(409, "Successfully processed events cannot be replayed");
        }
        if (status == InboundEventStatus.IGNORED) {
            throw new ApiException(409, "Unsupported event cannot be replayed as a transient failure");
        }
        if (status == InboundEventStatus.PROCESSING) {
            if (!isStaleProcessing(event, now)) {
                throw new ApiException(409, "Event is already processing");
            }
            event.markFailed("Processing interrupted; explicit replay required", now);
        }
        event.markProcessing(now);
        return events.save(event);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSucceeded(UUID eventId, UUID syncOperationId) {
        MarketplaceInboundEvent event = require(eventId);
        event.markSucceeded(syncOperationId, Instant.now());
        events.save(event);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(UUID eventId, String error) {
        MarketplaceInboundEvent event = require(eventId);
        event.markFailed(sanitize(error), Instant.now());
        events.save(event);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markIgnored(UUID eventId, String reason) {
        markIgnored(eventId, TenantContext.tenantId(), reason);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markIgnored(UUID eventId, UUID tenantId, String reason) {
        MarketplaceInboundEvent event = events
                .findByIdAndTenantId(eventId, tenantId)
                .orElseThrow(() -> new ApiException(404, "Inbound event not found"));
        if (event.getProcessingStatus() == InboundEventStatus.SUCCEEDED
                || event.getProcessingStatus() == InboundEventStatus.DUPLICATE) {
            return;
        }
        event.markIgnored(sanitize(reason), Instant.now());
        events.save(event);
    }

    static boolean isStaleProcessing(MarketplaceInboundEvent event, Instant now) {
        return event.getProcessingStatus() == InboundEventStatus.PROCESSING
                && event.getUpdatedAt() != null
                && event.getUpdatedAt().plus(PROCESSING_STALE).isBefore(now);
    }

    private MarketplaceInboundEvent require(UUID id) {
        return events.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Inbound event not found"));
    }

    private static String sanitize(String message) {
        if (message == null || message.isBlank()) {
            return "Inbound event processing failed";
        }
        String lower = message.toLowerCase();
        if (lower.contains("authorization")
                || lower.contains("apikey")
                || lower.contains("password")
                || lower.contains("secret")
                || lower.contains("token")) {
            return "Inbound event processing failed (details redacted)";
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
