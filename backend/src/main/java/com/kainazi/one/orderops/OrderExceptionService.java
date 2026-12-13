package com.kainazi.one.orderops;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderExceptionService {

    private final OrderExceptionRepository exceptions;
    private final OrderExceptionHistoryRepository history;
    private final OrderService orders;
    private final ChannelConnectionService channels;
    private final OrderActivityService activity;

    public OrderExceptionService(
            OrderExceptionRepository exceptions,
            OrderExceptionHistoryRepository history,
            @Lazy OrderService orders,
            ChannelConnectionService channels,
            OrderActivityService activity) {
        this.exceptions = exceptions;
        this.history = history;
        this.orders = orders;
        this.channels = channels;
        this.activity = activity;
    }

    @Transactional
    public OrderOpsDtos.ExceptionResponse create(OrderOpsDtos.CreateExceptionRequest request) {
        UUID tenantId = TenantContext.tenantId();
        if (request.orderId() != null) {
            orders.get(request.orderId());
        }
        if (request.channelConnectionId() != null) {
            channels.requireOwnedConnection(request.channelConnectionId());
        }
        Instant now = Instant.now();
        OrderExceptionEntity entity = new OrderExceptionEntity(
                UUID.randomUUID(),
                tenantId,
                request.orderId(),
                request.channelConnectionId(),
                request.exceptionType(),
                request.description().trim(),
                now);
        exceptions.save(entity);
        history.save(new OrderExceptionHistory(
                UUID.randomUUID(),
                tenantId,
                entity.getId(),
                null,
                ExceptionStatus.OPEN.name(),
                "Exception created",
                TenantContext.userId(),
                now));
        if (entity.getOrderId() != null) {
            activity.record(
                    entity.getOrderId(),
                    "EXCEPTION_CREATED",
                    Map.of("type", entity.getExceptionType().name(), "exceptionId", entity.getId().toString()));
        }
        return toResponse(entity);
    }

    /**
     * Creates an OPEN exception for an actionable failure, or returns the existing OPEN one with the same
     * {@code sourceReference} so retries do not spam the queue.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public OrderOpsDtos.ExceptionResponse ensureOpenForSource(
            OrderExceptionType type,
            UUID orderId,
            UUID channelConnectionId,
            String sourceReference,
            String description) {
        UUID tenantId = TenantContext.tenantId();
        if (orderId != null) {
            orders.get(orderId);
        }
        if (channelConnectionId != null) {
            channels.requireOwnedConnection(channelConnectionId);
        }
        String ref = sourceReference == null || sourceReference.isBlank() ? null : sourceReference.trim();
        if (ref != null) {
            var existing = exceptions.findFirstByTenantIdAndSourceReferenceAndStatus(
                    tenantId, ref, ExceptionStatus.OPEN);
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }
        Instant now = Instant.now();
        String desc = description == null || description.isBlank() ? type.name() : description.trim();
        if (desc.length() > 1000) {
            desc = desc.substring(0, 1000);
        }
        OrderExceptionEntity entity = new OrderExceptionEntity(
                UUID.randomUUID(),
                tenantId,
                orderId,
                channelConnectionId,
                type,
                desc,
                ref,
                now);
        exceptions.save(entity);
        history.save(new OrderExceptionHistory(
                UUID.randomUUID(),
                tenantId,
                entity.getId(),
                null,
                ExceptionStatus.OPEN.name(),
                "Exception created from operational failure",
                TenantContext.userId(),
                now));
        if (orderId != null) {
            activity.record(
                    orderId,
                    "EXCEPTION_CREATED",
                    Map.of("type", type.name(), "exceptionId", entity.getId().toString()));
        }
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public OrderOpsDtos.ExceptionPageResponse list(
            ExceptionStatus status, OrderExceptionType type, UUID orderId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
        Page<OrderExceptionEntity> result = exceptions.search(
                TenantContext.tenantId(),
                status,
                type,
                orderId,
                PageRequest.of(page, size, PageSorts.desc("createdAt")));
        return new OrderOpsDtos.ExceptionPageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public OrderOpsDtos.ExceptionDetailResponse get(UUID id) {
        OrderExceptionEntity entity = require(id);
        List<OrderOpsDtos.ExceptionHistoryResponse> hist = history
                .findByTenantIdAndExceptionIdOrderByCreatedAtAsc(TenantContext.tenantId(), id)
                .stream()
                .map(h -> new OrderOpsDtos.ExceptionHistoryResponse(
                        h.getId(),
                        h.getFromStatus(),
                        h.getToStatus(),
                        h.getNote(),
                        h.getActorUserId(),
                        h.getCreatedAt()))
                .toList();
        return new OrderOpsDtos.ExceptionDetailResponse(toResponse(entity), hist);
    }

    @Transactional
    public OrderOpsDtos.ExceptionResponse resolve(UUID id, OrderOpsDtos.ResolveExceptionRequest request) {
        OrderExceptionEntity entity = require(id);
        if (entity.getStatus() == ExceptionStatus.RESOLVED) {
            throw new ApiException(409, "Exception is already resolved");
        }
        Instant now = Instant.now();
        String from = entity.getStatus().name();
        entity.resolve(TenantContext.userId(), now);
        exceptions.save(entity);
        history.save(new OrderExceptionHistory(
                UUID.randomUUID(),
                entity.getTenantId(),
                entity.getId(),
                from,
                ExceptionStatus.RESOLVED.name(),
                request == null ? null : blank(request.note()),
                TenantContext.userId(),
                now));
        if (entity.getOrderId() != null) {
            activity.record(
                    entity.getOrderId(),
                    "EXCEPTION_RESOLVED",
                    Map.of("exceptionId", entity.getId().toString()));
        }
        return toResponse(entity);
    }

    private OrderExceptionEntity require(UUID id) {
        return exceptions
                .findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Exception not found"));
    }

    private OrderOpsDtos.ExceptionResponse toResponse(OrderExceptionEntity entity) {
        return new OrderOpsDtos.ExceptionResponse(
                entity.getId(),
                entity.getOrderId(),
                entity.getChannelConnectionId(),
                entity.getExceptionType(),
                entity.getDescription(),
                entity.getSourceReference(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getResolvedAt(),
                entity.getResolvedByUserId());
    }

    private static String blank(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
