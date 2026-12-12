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
@Table(name = "marketplace_sync_operations")
public class MarketplaceSyncOperation {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "marketplace_code", nullable = false, length = 32)
    private String marketplaceCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, length = 32)
    private SyncOperationType operationType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SyncDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SyncStatus status;

    @Column(name = "correlation_id", nullable = false, length = 80)
    private String correlationId;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "processing_lease_expires_at")
    private Instant processingLeaseExpiresAt;

    @Column(name = "processing_owner", length = 80)
    private String processingOwner;

    @Column(name = "last_error_code", length = 80)
    private String lastErrorCode;

    @Column(name = "last_error_message", length = 500)
    private String lastErrorMessage;

    @Column(name = "result_summary", length = 500)
    private String resultSummary;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MarketplaceSyncOperation() {
    }

    public MarketplaceSyncOperation(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String marketplaceCode,
            SyncOperationType operationType,
            SyncDirection direction,
            String correlationId,
            String idempotencyKey,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.marketplaceCode = marketplaceCode;
        this.operationType = operationType;
        this.direction = direction;
        this.status = SyncStatus.PENDING;
        this.correlationId = correlationId;
        this.idempotencyKey = idempotencyKey;
        this.attemptCount = 0;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getChannelConnectionId() { return channelConnectionId; }
    public String getMarketplaceCode() { return marketplaceCode; }
    public SyncOperationType getOperationType() { return operationType; }
    public SyncDirection getDirection() { return direction; }
    public SyncStatus getStatus() { return status; }
    public String getCorrelationId() { return correlationId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getProcessingLeaseExpiresAt() { return processingLeaseExpiresAt; }
    public String getProcessingOwner() { return processingOwner; }
    public String getLastErrorCode() { return lastErrorCode; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public String getResultSummary() { return resultSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void markProcessing(Instant at, Instant leaseExpiresAt, String owner) {
        this.status = SyncStatus.PROCESSING;
        this.startedAt = at;
        this.processingLeaseExpiresAt = leaseExpiresAt;
        this.processingOwner = owner;
        this.attemptCount = this.attemptCount + 1;
        this.completedAt = null;
        this.updatedAt = at;
    }

    /** @deprecated use {@link #markProcessing(Instant, Instant, String)} */
    public void markProcessing(Instant at) {
        markProcessing(at, at.plusSeconds(900), "legacy");
    }

    public void markSucceeded(String summary, Instant at) {
        this.status = SyncStatus.SUCCEEDED;
        this.resultSummary = truncate(summary);
        this.lastErrorCode = null;
        this.lastErrorMessage = null;
        this.completedAt = at;
        this.processingLeaseExpiresAt = null;
        this.processingOwner = null;
        this.updatedAt = at;
    }

    public void markFailed(String errorCode, String errorMessage, boolean retryable, Instant at) {
        this.status = retryable ? SyncStatus.RETRY_SCHEDULED : SyncStatus.FAILED;
        this.lastErrorCode = truncate(errorCode, 80);
        this.lastErrorMessage = truncate(errorMessage);
        this.completedAt = at;
        this.processingLeaseExpiresAt = null;
        this.processingOwner = null;
        this.updatedAt = at;
    }

    public boolean leaseExpired(Instant now) {
        return status == SyncStatus.PROCESSING
                && processingLeaseExpiresAt != null
                && !processingLeaseExpiresAt.isAfter(now);
    }

    /** Test/admin helper: shorten an active PROCESSING lease without starting a new attempt. */
    public void overrideLeaseExpiresAt(Instant leaseExpiresAt) {
        this.processingLeaseExpiresAt = leaseExpiresAt;
        this.updatedAt = Instant.now();
    }

    private String truncate(String value) {
        return truncate(value, 500);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
