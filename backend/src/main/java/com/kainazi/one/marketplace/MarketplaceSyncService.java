package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceSyncService {

    private final MarketplaceSyncOperationRepository operations;
    private final MarketplaceSyncAttemptRepository attempts;

    public MarketplaceSyncService(
            MarketplaceSyncOperationRepository operations, MarketplaceSyncAttemptRepository attempts) {
        this.operations = operations;
        this.attempts = attempts;
    }

    @Transactional(readOnly = true)
    public MarketplaceDtos.SyncPageResponse list(UUID channelConnectionId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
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

    @Transactional
    public MarketplaceSyncOperation begin(
            ChannelConnection connection,
            SyncOperationType type,
            SyncDirection direction,
            String idempotencyKey,
            String correlationId) {
        Optional<MarketplaceSyncOperation> existing =
                operations.findByTenantIdAndIdempotencyKey(TenantContext.tenantId(), idempotencyKey);
        if (existing.isPresent()) {
            MarketplaceSyncOperation op = existing.get();
            if (op.getStatus() == SyncStatus.SUCCEEDED) {
                return op;
            }
            if (op.getStatus() == SyncStatus.PROCESSING) {
                throw new ApiException(409, "Sync operation is already processing");
            }
        }
        Instant now = Instant.now();
        MarketplaceSyncOperation operation = existing.orElseGet(() -> operations.save(new MarketplaceSyncOperation(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                connection.getId(),
                connection.getChannelType().name(),
                type,
                direction,
                correlationId,
                idempotencyKey,
                now)));
        operation.markProcessing(now);
        operations.save(operation);
        attempts.save(new MarketplaceSyncAttempt(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                operation.getId(),
                operation.getAttemptCount(),
                now));
        return operation;
    }

    /**
     * Failure bookkeeping (attempt/operation FAILED rows) must survive the rethrown exception when this is
     * the outermost transaction, hence noRollbackFor. Callers that are themselves transactional still roll back.
     */
    @Transactional(noRollbackFor = RuntimeException.class)
    public <T> T complete(
            MarketplaceSyncOperation operation,
            Function<MarketplaceSyncAttempt, T> work,
            Function<T, String> summaryFn) {
        MarketplaceSyncAttempt attempt = currentAttempt(operation);
        try {
            T result = work.apply(attempt);
            Instant now = Instant.now();
            String summary = summaryFn.apply(result);
            attempt.markSucceeded(summary, now);
            attempts.save(attempt);
            operation.markSucceeded(summary, now);
            operations.save(operation);
            return result;
        } catch (RuntimeException ex) {
            Instant now = Instant.now();
            boolean retryable = isRetryable(ex);
            String code = ex instanceof ApiException api ? String.valueOf(api.getStatus()) : "ERROR";
            String message = sanitize(ex.getMessage());
            attempt.markFailed(code, message, retryable, now);
            attempts.save(attempt);
            operation.markFailed(code, message, retryable, now);
            operations.save(operation);
            throw ex;
        }
    }

    private MarketplaceSyncAttempt currentAttempt(MarketplaceSyncOperation operation) {
        return attempts
                .findBySyncOperationIdAndTenantIdOrderByAttemptNumberAsc(operation.getId(), TenantContext.tenantId())
                .stream()
                .filter(a -> a.getAttemptNumber() == operation.getAttemptCount())
                .findFirst()
                .orElseThrow(() -> new ApiException(500, "Missing sync attempt row"));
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
        if (lower.contains("authorization") || lower.contains("apikey") || lower.contains("password") || lower.contains("secret")) {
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
                op.getStatus(),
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
                attempt.getStatus(),
                attempt.getStartedAt(),
                attempt.getCompletedAt(),
                attempt.getErrorCode(),
                attempt.getErrorMessage(),
                attempt.getResponseSummary());
    }
}
