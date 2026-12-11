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
@Table(name = "marketplace_sync_attempts")
public class MarketplaceSyncAttempt {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "sync_operation_id", nullable = false, length = 36)
    private UUID syncOperationId;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SyncStatus status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_code", length = 80)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "response_summary", length = 500)
    private String responseSummary;

    protected MarketplaceSyncAttempt() {
    }

    public MarketplaceSyncAttempt(
            UUID id, UUID tenantId, UUID syncOperationId, int attemptNumber, Instant startedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.syncOperationId = syncOperationId;
        this.attemptNumber = attemptNumber;
        this.status = SyncStatus.PROCESSING;
        this.startedAt = startedAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getSyncOperationId() { return syncOperationId; }
    public int getAttemptNumber() { return attemptNumber; }
    public SyncStatus getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public String getResponseSummary() { return responseSummary; }

    public void markSucceeded(String summary, Instant at) {
        this.status = SyncStatus.SUCCEEDED;
        this.responseSummary = truncate(summary);
        this.completedAt = at;
    }

    public void markFailed(String errorCode, String errorMessage, boolean retryable, Instant at) {
        this.status = retryable ? SyncStatus.RETRY_SCHEDULED : SyncStatus.FAILED;
        this.errorCode = truncate(errorCode, 80);
        this.errorMessage = truncate(errorMessage);
        this.completedAt = at;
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
