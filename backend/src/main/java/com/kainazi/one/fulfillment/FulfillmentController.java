package com.kainazi.one.fulfillment;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FulfillmentController {

    private final FulfillmentService fulfillmentService;

    public FulfillmentController(FulfillmentService fulfillmentService) {
        this.fulfillmentService = fulfillmentService;
    }

    @GetMapping("/api/fulfillments")
    public FulfillmentDtos.FulfillmentPageResponse list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) FulfillmentStatus status,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return fulfillmentService.list(q, status, orderId, warehouseId, page, size);
    }

    @PostMapping("/api/orders/{orderId}/fulfillments")
    @ResponseStatus(HttpStatus.CREATED)
    public FulfillmentDtos.FulfillmentResponse create(
            @PathVariable UUID orderId, @RequestBody(required = false) @Valid FulfillmentDtos.CreateFulfillmentRequest request) {
        return fulfillmentService.create(orderId, request == null ? new FulfillmentDtos.CreateFulfillmentRequest(List.of()) : request);
    }

    @GetMapping("/api/fulfillments/{id}")
    public FulfillmentDtos.FulfillmentResponse get(@PathVariable UUID id) {
        return fulfillmentService.get(id);
    }

    @GetMapping("/api/fulfillments/{id}/history")
    public List<FulfillmentDtos.StatusHistoryResponse> history(@PathVariable UUID id) {
        return fulfillmentService.history(id);
    }

    @GetMapping("/api/fulfillments/{id}/pick-tasks")
    public List<FulfillmentDtos.PickTaskResponse> pickTasks(
            @PathVariable UUID id, @RequestParam(required = false) UUID warehouseId) {
        return fulfillmentService.listPickTasks(id, warehouseId);
    }

    @PostMapping("/api/pick-tasks/{id}/pick")
    public FulfillmentDtos.PickTaskResponse pick(
            @PathVariable UUID id, @Valid @RequestBody FulfillmentDtos.PickRequest request) {
        return fulfillmentService.pick(id, request);
    }

    @PostMapping("/api/pick-tasks/{id}/complete")
    public FulfillmentDtos.PickTaskResponse completePick(@PathVariable UUID id) {
        return fulfillmentService.completePick(id);
    }

    @PostMapping("/api/fulfillments/{id}/cancel")
    public FulfillmentDtos.FulfillmentResponse cancel(
            @PathVariable UUID id, @RequestBody(required = false) @Valid FulfillmentDtos.CancelRequest request) {
        return fulfillmentService.cancel(id, request == null ? new FulfillmentDtos.CancelRequest(null) : request);
    }

    @PostMapping("/api/fulfillments/{id}/packages")
    @ResponseStatus(HttpStatus.CREATED)
    public FulfillmentDtos.PackageResponse createPackage(
            @PathVariable UUID id, @RequestBody(required = false) @Valid FulfillmentDtos.CreatePackageRequest request) {
        return fulfillmentService.createPackage(
                id, request == null ? new FulfillmentDtos.CreatePackageRequest(null, null, null, null, null) : request);
    }

    @GetMapping("/api/fulfillments/{id}/packages")
    public List<FulfillmentDtos.PackageResponse> listPackages(@PathVariable UUID id) {
        return fulfillmentService.listPackages(id);
    }

    @PutMapping("/api/packages/{id}")
    public FulfillmentDtos.PackageResponse updatePackage(
            @PathVariable UUID id, @Valid @RequestBody FulfillmentDtos.UpdatePackageRequest request) {
        return fulfillmentService.updatePackage(id, request);
    }

    @PostMapping("/api/packages/{id}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public FulfillmentDtos.PackageResponse addPackageItem(
            @PathVariable UUID id, @Valid @RequestBody FulfillmentDtos.AddPackageItemRequest request) {
        return fulfillmentService.addPackageItem(id, request);
    }

    @PostMapping("/api/packages/{id}/pack")
    public FulfillmentDtos.PackageResponse pack(@PathVariable UUID id) {
        return fulfillmentService.markPacked(id);
    }

    @PostMapping("/api/packages/{id}/dispatch")
    public FulfillmentDtos.ShipmentResponse dispatch(
            @PathVariable UUID id, @RequestBody(required = false) @Valid FulfillmentDtos.DispatchRequest request) {
        return fulfillmentService.dispatch(id, request == null ? new FulfillmentDtos.DispatchRequest(null, null) : request);
    }

    @GetMapping("/api/shipments")
    public FulfillmentDtos.ShipmentPageResponse listShipments(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String bookingStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return fulfillmentService.listShipments(q, bookingStatus, page, size);
    }

    @GetMapping("/api/shipments/{id}")
    public FulfillmentDtos.ShipmentResponse getShipment(@PathVariable UUID id) {
        return fulfillmentService.getShipment(id);
    }
}
