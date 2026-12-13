package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Independent transaction boundaries for marketplace sync bookkeeping.
 *
 * <p>PENDING/PROCESSING rows and SUCCESS/FAILED finals must commit even when an outer caller rolls back
 * after an external API failure. External HTTP must not run inside these methods.
 */
@Service
public class MarketplaceSyncTx {

    /** How long a PROCESSING lease lasts before another worker may recover the row. */
    public static final Duration PROCESSING_LEASE = Duration.ofMinutes(15);

    private final MarketplaceSyncOperationRepository operations;
    private final MarketplaceSyncAttemptRepository attempts;

    public MarketplaceSyncTx(
            MarketplaceSyncOperationRepository operations, MarketplaceSyncAttemptRepository attempts) {
        this.operations = operations;
        this.attempts = attempts;
    }

    /**
     * Creates or reclaims an operation and marks it PROCESSING with a DB-backed lease.
     * Commits before returning so external work runs outside this transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public MarketplaceSyncOperation beginCommitted(
            ChannelConnection connection,
            SyncOperationType type,
            SyncDirection direction,
            String idempotencyKey,
            String correlationId,
            String owner) {
        UUID tenantId = TenantContext.tenantId();
        Instant now = Instant.now();
        Optional<MarketplaceSyncOperation> existing =
                operations.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
        if (existing.isPresent()) {
            MarketplaceSyncOperation op = existing.get();
            if (op.getStatus() == SyncStatus.SUCCEEDED) {
                return op;
            }
            if (op.getStatus() == SyncStatus.PROCESSING) {
                if (!op.leaseExpired(now)) {
                    throw new ApiException(409, "Sync operation is already processing");
                }
                // Abandoned lease: mark FAILED without replaying the external call automatically.
                op.markFailed("LEASE_EXPIRED", "Processing lease expired; manual or explicit retry required", true, now);
                operations.save(op);
                failOpenAttempt(op, now, "LEASE_EXPIRED", "Processing lease expired", true);
            }
            if (op.getStatus() == SyncStatus.CANCELLED) {
                throw new ApiException(409, "Sync operation was cancelled");
            }
            // FAILED / RETRY_SCHEDULED (API: FAILED_RETRYABLE): explicit retry via same idempotency key.
            return claim(op, now, owner);
        }

        MarketplaceSyncOperation created = operations.save(new MarketplaceSyncOperation(
                UUID.randomUUID(),
                tenantId,
                connection.getId(),
                connection.getChannelType().name(),
                type,
                direction,
                correlationId,
                idempotencyKey,
                now));
        return claim(created, now, owner);
    }

    /**
     * Expires an abandoned PROCESSING row without starting a new attempt.
     * Safe for schedulers or admin recovery; does not call external APIs.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean expireAbandonedLease(UUID operationId) {
        MarketplaceSyncOperation op = operations
                .findByIdAndTenantId(operationId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Sync operation not found"));
        Instant now = Instant.now();
        if (op.getStatus() != SyncStatus.PROCESSING || !op.leaseExpired(now)) {
            return false;
        }
        op.markFailed("LEASE_EXPIRED", "Processing lease expired; manual or explicit retry required", true, now);
        operations.save(op);
        failOpenAttempt(op, now, "LEASE_EXPIRED", "Processing lease expired", true);
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSucceeded(UUID operationId, int attemptNumber, String summary) {
        MarketplaceSyncOperation op = require(operationId);
        MarketplaceSyncAttempt attempt = requireAttempt(operationId, attemptNumber);
        Instant now = Instant.now();
        attempt.markSucceeded(summary, now);
        attempts.save(attempt);
        op.markSucceeded(summary, now);
        operations.save(op);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(
            UUID operationId, int attemptNumber, String errorCode, String errorMessage, boolean retryable) {
        MarketplaceSyncOperation op = require(operationId);
        MarketplaceSyncAttempt attempt = requireAttempt(operationId, attemptNumber);
        Instant now = Instant.now();
        attempt.markFailed(errorCode, errorMessage, retryable, now);
        attempts.save(attempt);
        op.markFailed(errorCode, errorMessage, retryable, now);
        operations.save(op);
    }

    private MarketplaceSyncOperation claim(MarketplaceSyncOperation op, Instant now, String owner) {
        Instant lease = now.plus(PROCESSING_LEASE);
        op.markProcessing(now, lease, owner == null || owner.isBlank() ? UUID.randomUUID().toString() : owner);
        operations.save(op);
        attempts.save(new MarketplaceSyncAttempt(
                UUID.randomUUID(),
                op.getTenantId(),
                op.getId(),
                op.getAttemptCount(),
                now));
        return op;
    }

    private void failOpenAttempt(
            MarketplaceSyncOperation op, Instant now, String code, String message, boolean retryable) {
        attempts
                .findBySyncOperationIdAndTenantIdOrderByAttemptNumberAsc(op.getId(), op.getTenantId())
                .stream()
                .filter(a -> a.getAttemptNumber() == op.getAttemptCount()
                        && a.getStatus() == SyncStatus.PROCESSING)
                .findFirst()
                .ifPresent(a -> {
                    a.markFailed(code, message, retryable, now);
                    attempts.save(a);
                });
    }

    private MarketplaceSyncOperation require(UUID id) {
        return operations
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Sync operation not found"));
    }

    /**
     * Loads an attempt in a new read-only transaction so outer REPEATABLE READ snapshots
     * (started before {@link #beginCommitted}) can still observe the committed attempt row.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public MarketplaceSyncAttempt requireAttemptVisible(UUID operationId, int attemptNumber) {
        return requireAttempt(operationId, attemptNumber);
    }

    private MarketplaceSyncAttempt requireAttempt(UUID operationId, int attemptNumber) {
        return attempts
                .findBySyncOperationIdAndTenantIdOrderByAttemptNumberAsc(operationId, TenantContext.tenantId())
                .stream()
                .filter(a -> a.getAttemptNumber() == attemptNumber)
                .findFirst()
                .orElseThrow(() -> new ApiException(500, "Missing sync attempt row"));
    }
}
