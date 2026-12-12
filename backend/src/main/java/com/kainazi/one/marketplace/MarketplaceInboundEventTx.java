package com.kainazi.one.marketplace;

import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Independent commits for inbound event durability (survive processing failures). */
@Service
public class MarketplaceInboundEventTx {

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
        MarketplaceInboundEvent event = require(eventId);
        event.markProcessing(Instant.now());
        events.save(event);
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
        MarketplaceInboundEvent event = require(eventId);
        event.markIgnored(sanitize(reason), Instant.now());
        events.save(event);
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
