package com.kainazi.one.marketplace;

/**
 * Maps persisted {@link SyncStatus} to API labels. {@code RETRY_SCHEDULED} is stored for Flyway CHECK
 * compatibility but is not scheduled; clients see {@code FAILED_RETRYABLE}.
 */
public final class SyncStatusApi {

    public static final String FAILED_RETRYABLE = "FAILED_RETRYABLE";

    private SyncStatusApi() {
    }

    public static String toApi(SyncStatus status) {
        if (status == SyncStatus.RETRY_SCHEDULED) {
            return FAILED_RETRYABLE;
        }
        return status == null ? null : status.name();
    }

    public static boolean isRetryableFailure(SyncStatus status) {
        return status == SyncStatus.RETRY_SCHEDULED || status == SyncStatus.FAILED;
    }
}
