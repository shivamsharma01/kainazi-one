package com.kainazi.one.returns;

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
public class ReturnController {

    private final ReturnService returnService;

    public ReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    @GetMapping("/api/returns")
    public ReturnDtos.ReturnPageResponse list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ReturnType returnType,
            @RequestParam(required = false) ReturnStatus status,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return returnService.list(q, returnType, status, warehouseId, fromDate, toDate, page, size);
    }

    @PostMapping("/api/orders/{orderId}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnDtos.ReturnResponse createCustomerReturn(
            @PathVariable UUID orderId, @Valid @RequestBody ReturnDtos.CreateCustomerReturnRequest request) {
        return returnService.createCustomerReturn(orderId, request);
    }

    @PostMapping("/api/shipments/{shipmentId}/rto")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnDtos.ReturnResponse createRto(
            @PathVariable UUID shipmentId, @Valid @RequestBody ReturnDtos.CreateRtoRequest request) {
        return returnService.createRto(shipmentId, request);
    }

    @GetMapping("/api/orders/{orderId}/return-eligibility")
    public ReturnDtos.EligibilityResponse eligibility(@PathVariable UUID orderId) {
        return returnService.eligibility(orderId);
    }

    @GetMapping("/api/returns/{id}")
    public ReturnDtos.ReturnResponse get(@PathVariable UUID id) {
        return returnService.get(id);
    }

    @GetMapping("/api/returns/{id}/history")
    public List<ReturnDtos.StatusHistoryResponse> history(@PathVariable UUID id) {
        return returnService.history(id);
    }

    @PostMapping("/api/returns/{id}/approve")
    public ReturnDtos.ReturnResponse approve(
            @PathVariable UUID id, @RequestBody(required = false) @Valid ReturnDtos.TransitionRequest request) {
        return returnService.approve(id, request == null ? new ReturnDtos.TransitionRequest(null) : request);
    }

    @PostMapping("/api/returns/{id}/mark-in-transit")
    public ReturnDtos.ReturnResponse markInTransit(
            @PathVariable UUID id, @RequestBody(required = false) @Valid ReturnDtos.TransitionRequest request) {
        return returnService.markInTransit(id, request == null ? new ReturnDtos.TransitionRequest(null) : request);
    }

    @PostMapping("/api/returns/{id}/reject")
    public ReturnDtos.ReturnResponse reject(@PathVariable UUID id, @Valid @RequestBody ReturnDtos.RejectRequest request) {
        return returnService.reject(id, request);
    }

    @PostMapping("/api/returns/{id}/cancel")
    public ReturnDtos.ReturnResponse cancel(@PathVariable UUID id, @Valid @RequestBody ReturnDtos.CancelRequest request) {
        return returnService.cancel(id, request);
    }

    @PostMapping("/api/returns/{id}/receive")
    public ReturnDtos.ReturnResponse receive(@PathVariable UUID id, @Valid @RequestBody ReturnDtos.ReceiveRequest request) {
        return returnService.receive(id, request);
    }

    @PostMapping("/api/returns/{id}/inspect")
    public ReturnDtos.ReturnResponse inspect(@PathVariable UUID id, @Valid @RequestBody ReturnDtos.InspectRequest request) {
        return returnService.inspect(id, request);
    }

    @PostMapping("/api/returns/{id}/complete")
    public ReturnDtos.ReturnResponse complete(
            @PathVariable UUID id, @RequestBody(required = false) @Valid ReturnDtos.TransitionRequest request) {
        return returnService.complete(id, request == null ? new ReturnDtos.TransitionRequest(null) : request);
    }
}
