package com.kainazi.one.orderops;

import com.kainazi.one.order.OrderService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderExceptionService {

    private final OrderExceptionRepository exceptions;
    private final OrderExceptionHistoryRepository history;
    private final OrderService orders;
    private final OrderActivityService activity;

    public OrderExceptionService(
            OrderExceptionRepository exceptions,
            OrderExceptionHistoryRepository history,
            @Lazy OrderService orders,
            OrderActivityService activity) {
        this.exceptions = exceptions;
        this.history = history;
        this.orders = orders;
        this.activity = activity;
    }

    @Transactional
    public OrderOpsDtos.ExceptionResponse create(OrderOpsDtos.CreateExceptionRequest request) {
        UUID tenantId = TenantContext.tenantId();
        if (request.orderId() != null) {
            orders.get(request.orderId());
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
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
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
