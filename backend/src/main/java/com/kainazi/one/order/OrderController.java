package com.kainazi.one.order;

import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/api/orders")
    public OrderDtos.OrderPageResponse list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String internalOrderId,
            @RequestParam(required = false) String externalOrderId,
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) UUID channelConnectionId,
            @RequestParam(required = false) com.kainazi.one.channel.ChannelType channelType,
            @RequestParam(required = false) OrderSource source,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant slaBefore,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant slaAfter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return orderService.list(
                q,
                internalOrderId,
                externalOrderId,
                sku,
                warehouseId,
                status,
                channelConnectionId,
                channelType,
                source,
                fromDate,
                toDate,
                slaBefore,
                slaAfter,
                page,
                size,
                sort);
    }

    @PostMapping("/api/orders/bulk-preview")
    public OrderDtos.BulkPreviewResponse bulkPreview(@Valid @RequestBody OrderDtos.BulkPreviewRequest request) {
        return orderService.previewBulk(request);
    }

    @GetMapping("/api/orders/{id}")
    public OrderDtos.OrderResponse get(@PathVariable UUID id) {
        return orderService.get(id);
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDtos.OrderResponse create(@Valid @RequestBody OrderDtos.CreateOrderRequest request) {
        return orderService.create(request);
    }

    @PostMapping("/api/orders/{id}/confirm")
    public OrderDtos.OrderResponse confirm(
            @PathVariable UUID id, @RequestBody(required = false) @Valid OrderDtos.TransitionRequest request) {
        return orderService.confirm(id, request == null ? new OrderDtos.TransitionRequest(null) : request);
    }

    @PostMapping("/api/orders/{id}/hold")
    public OrderDtos.OrderResponse hold(
            @PathVariable UUID id, @RequestBody(required = false) @Valid OrderDtos.TransitionRequest request) {
        return orderService.hold(id, request == null ? new OrderDtos.TransitionRequest(null) : request);
    }

    @PostMapping("/api/orders/{id}/reopen")
    public OrderDtos.OrderResponse reopen(
            @PathVariable UUID id, @RequestBody(required = false) @Valid OrderDtos.TransitionRequest request) {
        return orderService.releaseHold(id, request == null ? new OrderDtos.TransitionRequest(null) : request);
    }

    @PostMapping("/api/orders/{id}/cancel")
    public OrderDtos.OrderResponse cancel(
            @PathVariable UUID id, @Valid @RequestBody OrderDtos.CancelRequest request) {
        return orderService.cancel(id, request);
    }

    @GetMapping("/api/orders/{id}/history")
    public List<OrderDtos.StatusHistoryResponse> history(@PathVariable UUID id) {
        return orderService.history(id);
    }

    @PostMapping("/api/orders/bulk-action")
    public OrderDtos.BulkActionResponse bulkAction(@Valid @RequestBody OrderDtos.BulkActionRequest request) {
        return orderService.bulkAction(request);
    }
}
