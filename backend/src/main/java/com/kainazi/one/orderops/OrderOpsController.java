package com.kainazi.one.orderops;

import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/order-ops")
public class OrderOpsController {

    private final FulfillmentBatchService batches;
    private final OrderExceptionService exceptions;
    private final OrderActivityService activity;
    private final OrderService orders;
    private final OrderOpsHooksImpl hooks;
    private final OperationalQueueService workQueues;

    public OrderOpsController(
            FulfillmentBatchService batches,
            OrderExceptionService exceptions,
            OrderActivityService activity,
            OrderService orders,
            OrderOpsHooksImpl hooks,
            OperationalQueueService workQueues) {
        this.batches = batches;
        this.exceptions = exceptions;
        this.activity = activity;
        this.orders = orders;
        this.hooks = hooks;
        this.workQueues = workQueues;
    }

    @GetMapping("/work-queues")
    public OrderOpsDtos.WorkQueuesResponse workQueues() {
        return workQueues.queues();
    }

    @GetMapping("/orders/{id}")
    public OrderOpsDtos.OpsOrderDetailResponse orderDetail(@PathVariable UUID id) {
        OrderDtos.OrderResponse order = orders.get(id);
        var extras = hooks.enrichSummaries(List.of(id)).get(id);
        List<OrderOpsDtos.ExceptionResponse> open = exceptions
                .list(ExceptionStatus.OPEN, null, id, 0, 50)
                .items();
        return new OrderOpsDtos.OpsOrderDetailResponse(
                order,
                activity.timeline(id),
                open,
                extras == null ? null : extras.batchId(),
                extras == null ? null : extras.batchNumber(),
                extras == null ? null : extras.fulfillmentStatus());
    }

    @GetMapping("/orders/{id}/timeline")
    public List<OrderOpsDtos.ActivityResponse> timeline(@PathVariable UUID id) {
        orders.get(id);
        return activity.timeline(id);
    }

    @PostMapping("/batches")
    public OrderOpsDtos.BatchResponse createBatch(@Valid @RequestBody OrderOpsDtos.CreateBatchRequest request) {
        return batches.create(request);
    }

    @GetMapping("/batches")
    public OrderOpsDtos.BatchPageResponse listBatches(
            @RequestParam(required = false) BatchStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return batches.list(status, page, size);
    }

    @GetMapping("/batches/{id}")
    public OrderOpsDtos.BatchDetailResponse getBatch(@PathVariable UUID id) {
        return batches.get(id);
    }

    @PostMapping("/batches/{id}/orders")
    public OrderOpsDtos.BatchDetailResponse addOrders(
            @PathVariable UUID id, @Valid @RequestBody OrderOpsDtos.BatchOrderIdsRequest request) {
        return batches.addOrders(id, request.orderIds());
    }

    @DeleteMapping("/batches/{id}/orders/{orderId}")
    public OrderOpsDtos.BatchDetailResponse removeOrder(@PathVariable UUID id, @PathVariable UUID orderId) {
        return batches.removeOrder(id, orderId);
    }

    @PostMapping("/batches/{id}/start")
    public OrderOpsDtos.BatchResponse start(@PathVariable UUID id) {
        return batches.start(id);
    }

    @PostMapping("/batches/{id}/complete")
    public OrderOpsDtos.BatchResponse complete(@PathVariable UUID id) {
        return batches.complete(id);
    }

    @PostMapping("/batches/{id}/cancel")
    public OrderOpsDtos.BatchResponse cancel(@PathVariable UUID id) {
        return batches.cancel(id);
    }

    @GetMapping("/batches/{id}/picklist")
    public OrderOpsDtos.PicklistResponse picklist(@PathVariable UUID id) {
        return batches.picklist(id);
    }

    @GetMapping(value = "/batches/{id}/picklist.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> picklistHtml(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"picklist-" + id + ".html\"")
                .body(batches.picklistHtml(id));
    }

    @PostMapping("/exceptions")
    public OrderOpsDtos.ExceptionResponse createException(
            @Valid @RequestBody OrderOpsDtos.CreateExceptionRequest request) {
        return exceptions.create(request);
    }

    @GetMapping("/exceptions")
    public OrderOpsDtos.ExceptionPageResponse listExceptions(
            @RequestParam(required = false) ExceptionStatus status,
            @RequestParam(required = false) OrderExceptionType type,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return exceptions.list(status, type, orderId, page, size);
    }

    @GetMapping("/exceptions/{id}")
    public OrderOpsDtos.ExceptionDetailResponse getException(@PathVariable UUID id) {
        return exceptions.get(id);
    }

    @PostMapping("/exceptions/{id}/resolve")
    public OrderOpsDtos.ExceptionResponse resolve(
            @PathVariable UUID id, @RequestBody(required = false) OrderOpsDtos.ResolveExceptionRequest request) {
        return exceptions.resolve(id, request == null ? new OrderOpsDtos.ResolveExceptionRequest(null) : request);
    }
}
