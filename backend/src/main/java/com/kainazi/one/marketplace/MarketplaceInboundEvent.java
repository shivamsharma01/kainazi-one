package com.kainazi.one.marketplace;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "marketplace_inbound_events")
public class MarketplaceInboundEvent {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "marketplace_code", nullable = false, length = 32)
    private String marketplaceCode;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "external_event_id", length = 160)
    private String externalEventId;

    @Column(name = "external_resource_id", length = 160)
    private String externalResourceId;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, length = 32)
    private InboundEventStatus processingStatus;

    @Column(name = "payload_digest", length = 64)
    private String payloadDigest;

    @Column(name = "sanitized_payload", length = 4000)
    private String sanitizedPayload;

    @Column(name = "processing_error", length = 500)
    private String processingError;

    @Column(name = "sync_operation_id", length = 36)
    private UUID syncOperationId;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MarketplaceInboundEvent() {
    }

    public MarketplaceInboundEvent(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String marketplaceCode,
            String eventType,
            String externalEventId,
            String externalResourceId,
            Instant receivedAt,
            String payloadDigest,
            String sanitizedPayload,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.marketplaceCode = marketplaceCode;
        this.eventType = eventType;
        this.externalEventId = externalEventId;
        this.externalResourceId = externalResourceId;
        this.receivedAt = receivedAt;
        this.processingStatus = InboundEventStatus.RECEIVED;
        this.payloadDigest = payloadDigest;
        this.sanitizedPayload = sanitizedPayload;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getChannelConnectionId() { return channelConnectionId; }
    public String getMarketplaceCode() { return marketplaceCode; }
    public String getEventType() { return eventType; }
    public String getExternalEventId() { return externalEventId; }
    public String getExternalResourceId() { return externalResourceId; }
    public Instant getReceivedAt() { return receivedAt; }
    public InboundEventStatus getProcessingStatus() { return processingStatus; }
    public String getPayloadDigest() { return payloadDigest; }
    public String getSanitizedPayload() { return sanitizedPayload; }
    public String getProcessingError() { return processingError; }
    public UUID getSyncOperationId() { return syncOperationId; }
    public Instant getProcessedAt() { return processedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markProcessing(Instant at) {
        this.processingStatus = InboundEventStatus.PROCESSING;
        this.updatedAt = at;
    }

    public void markSucceeded(UUID syncOperationId, Instant at) {
        this.processingStatus = InboundEventStatus.SUCCEEDED;
        this.syncOperationId = syncOperationId;
        this.processedAt = at;
        this.processingError = null;
        this.updatedAt = at;
    }

    public void markFailed(String error, Instant at) {
        this.processingStatus = InboundEventStatus.FAILED;
        this.processingError = truncate(error);
        this.processedAt = at;
        this.updatedAt = at;
    }

    public void markIgnored(String reason, Instant at) {
        this.processingStatus = InboundEventStatus.IGNORED;
        this.processingError = truncate(reason);
        this.processedAt = at;
        this.updatedAt = at;
    }

    public void markDuplicate(Instant at) {
        this.processingStatus = InboundEventStatus.DUPLICATE;
        this.processedAt = at;
        this.updatedAt = at;
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }
}
