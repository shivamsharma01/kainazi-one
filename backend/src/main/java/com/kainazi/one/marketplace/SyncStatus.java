package com.kainazi.one.marketplace;

/**
 * Sync lifecycle. {@link #RETRY_SCHEDULED} is the persisted name (Flyway CHECK) for a retryable
 * failure. Nothing schedules a retry; the same idempotency key may be retried explicitly. JSON
 * APIs serialize that value as {@code FAILED_RETRYABLE} via {@link SyncStatusApi}.
 */
public enum SyncStatus {
    PENDING,
    PROCESSING,
    SUCCEEDED,
    FAILED,
    /** Retryable failure awaiting explicit retry — not a scheduled job. */
    RETRY_SCHEDULED,
    CANCELLED
}
