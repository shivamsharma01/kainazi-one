package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.orderops.OrderExceptionService;
import com.kainazi.one.orderops.OrderExceptionType;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceSyncService {

    private static final Logger log = LoggerFactory.getLogger(MarketplaceSyncService.class);

    private final MarketplaceSyncOperationRepository operations;
    private final MarketplaceSyncAttemptRepository attempts;
    private final MarketplaceSyncTx syncTx;
    private final OrderExceptionService exceptions;

    public MarketplaceSyncService(
            MarketplaceSyncOperationRepository operations,
            MarketplaceSyncAttemptRepository attempts,
            MarketplaceSyncTx syncTx,
            @Lazy OrderExceptionService exceptions) {
        this.operations = operations;
        this.attempts = attempts;
        this.syncTx = syncTx;
        this.exceptions = exceptions;
    }

    @Transactional(readOnly = true)
    public MarketplaceDtos.SyncPageResponse list(UUID channelConnectionId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
        PageRequest pageable = PageRequest.of(page, size, PageSorts.desc("createdAt"));
        Page<MarketplaceSyncOperation> result = channelConnectionId == null
                ? operations.findByTenantIdOrderByCreatedAtDesc(TenantContext.tenantId(), pageable)
                : operations.findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(
                        TenantContext.tenantId(), channelConnectionId, pageable);
        return new MarketplaceDtos.SyncPageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public long countByStatuses(java.util.Collection<SyncStatus> statuses) {
        return operations.countByTenantIdAndStatusIn(TenantContext.tenantId(), statuses);
    }

    @Transactional(readOnly = true)
    public MarketplaceDtos.SyncOperationResponse get(UUID id) {
        return toResponse(require(id));
    }

    @Transactional(readOnly = true)
    public List<MarketplaceDtos.SyncAttemptResponse> listAttempts(UUID syncOperationId) {
        require(syncOperationId);
        return attempts
                .findBySyncOperationIdAndTenantIdOrderByAttemptNumberAsc(syncOperationId, TenantContext.tenantId())
                .stream()
                .map(this::toAttempt)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<MarketplaceSyncOperation> findSucceededByIdempotency(String idempotencyKey) {
        return operations
                .findByTenantIdAndIdempotencyKey(TenantContext.tenantId(), idempotencyKey)
                .filter(op -> op.getStatus() == SyncStatus.SUCCEEDED);
    }

    /**
     * Persists PENDING→PROCESSING (with lease) in an independent transaction, then returns.
     * Callers must run external HTTP outside any long-lived DB transaction and finish via {@link #complete}.
     */
    public MarketplaceSyncOperation begin(
            ChannelConnection connection,
            SyncOperationType type,
            SyncDirection direction,
            String idempotencyKey,
            String correlationId) {
        return syncTx.beginCommitted(
                connection, type, direction, idempotencyKey, correlationId, UUID.randomUUID().toString());
    }

    /**
     * Runs work outside the bookkeeping transactions. SUCCESS/FAILED are committed in separate
     * {@code REQUIRES_NEW} transactions so external failures never erase operation history.
     *
     * <p>Expired PROCESSING leases are recovered to RETRY_SCHEDULED/FAILED via {@link MarketplaceSyncTx};
     * reclaiming for a new attempt requires an explicit API retry with the same idempotency key.
     * Lease expiry alone never re-invokes a non-idempotent external call.
     */
    public <T> T complete(
            MarketplaceSyncOperation operation,
            Function<MarketplaceSyncAttempt, T> work,
            Function<T, String> summaryFn) {
        if (operation.getStatus() == SyncStatus.SUCCEEDED) {
            throw new ApiException(409, "Sync operation already succeeded");
        }
        if (operation.getStatus() != SyncStatus.PROCESSING) {
            throw new ApiException(409, "Sync operation is not processing");
        }
        MarketplaceSyncAttempt attempt = currentAttempt(operation);
        try {
            T result = work.apply(attempt);
            String summary = summaryFn.apply(result);
            syncTx.markSucceeded(operation.getId(), operation.getAttemptCount(), summary);
            operation.markSucceeded(summary, java.time.Instant.now());
            return result;
        } catch (RuntimeException ex) {
            boolean retryable = isRetryable(ex);
            String code = ex instanceof ApiException api ? String.valueOf(api.getStatus()) : "ERROR";
            String message = sanitize(ex.getMessage());
            log.warn(
                    "Marketplace sync failed syncId={} type={} code={} retryable={}",
                    operation.getId(),
                    operation.getOperationType(),
                    code,
                    retryable);
            syncTx.markFailed(operation.getId(), operation.getAttemptCount(), code, message, retryable);
            operation.markFailed(code, message, retryable, java.time.Instant.now());
            exceptions.ensureOpenForSource(
                    OrderExceptionType.MARKETPLACE_SYNC_FAILED,
                    null,
                    operation.getChannelConnectionId(),
                    "sync:" + operation.getId(),
                    "Marketplace " + operation.getOperationType() + " failed: " + message);
            throw ex;
        }
    }

    /** Recovers a single abandoned PROCESSING operation after its lease expires (no external retry). */
    public boolean recoverAbandoned(UUID operationId) {
        return syncTx.expireAbandonedLease(operationId);
    }

    private MarketplaceSyncAttempt currentAttempt(MarketplaceSyncOperation operation) {
        // Look up in a fresh transaction. Callers such as Tag Loop generate hold an outer
        // @Transactional started before beginCommitted (REQUIRES_NEW); under MySQL REPEATABLE READ
        // that outer snapshot cannot see the attempt row the inner TX just committed.
        return syncTx.requireAttemptVisible(operation.getId(), operation.getAttemptCount());
    }

    private boolean isRetryable(RuntimeException ex) {
        if (ex instanceof ApiException api) {
            return api.getStatus() >= 500 || api.getStatus() == 429;
        }
        return true;
    }

    private String sanitize(String message) {
        if (message == null || message.isBlank()) {
            return "Marketplace sync failed";
        }
        String lower = message.toLowerCase();
        if (lower.contains("authorization")
                || lower.contains("apikey")
                || lower.contains("password")
                || lower.contains("secret")
                || lower.contains("token")) {
            return "Marketplace sync failed (details redacted)";
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    private MarketplaceSyncOperation require(UUID id) {
        return operations
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Sync operation not found"));
    }

    private MarketplaceDtos.SyncOperationResponse toResponse(MarketplaceSyncOperation op) {
        return new MarketplaceDtos.SyncOperationResponse(
                op.getId(),
                op.getChannelConnectionId(),
                op.getMarketplaceCode(),
                op.getOperationType(),
                op.getDirection(),
                SyncStatusApi.toApi(op.getStatus()),
                op.getCorrelationId(),
                op.getIdempotencyKey(),
                op.getAttemptCount(),
                op.getStartedAt(),
                op.getCompletedAt(),
                op.getLastErrorCode(),
                op.getLastErrorMessage(),
                op.getResultSummary(),
                op.getCreatedAt(),
                op.getUpdatedAt());
    }

    private MarketplaceDtos.SyncAttemptResponse toAttempt(MarketplaceSyncAttempt attempt) {
        return new MarketplaceDtos.SyncAttemptResponse(
                attempt.getId(),
                attempt.getSyncOperationId(),
                attempt.getAttemptNumber(),
                SyncStatusApi.toApi(attempt.getStatus()),
                attempt.getStartedAt(),
                attempt.getCompletedAt(),
                attempt.getErrorCode(),
                attempt.getErrorMessage(),
                attempt.getResponseSummary());
    }
}
