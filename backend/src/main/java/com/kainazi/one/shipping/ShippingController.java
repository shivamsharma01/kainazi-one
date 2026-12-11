package com.kainazi.one.shipping;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ShippingController {

    private final ShippingService shipping;

    public ShippingController(ShippingService shipping) {
        this.shipping = shipping;
    }

    @GetMapping("/api/shipments/{id}/shipping")
    public ShippingDtos.ShipmentShippingResponse getShipping(@PathVariable UUID id) {
        return shipping.getShipment(id);
    }

    @PostMapping("/api/shipments/{id}/book")
    public ShippingDtos.ShipmentShippingResponse book(
            @PathVariable UUID id, @Valid @RequestBody ShippingDtos.BookShipmentRequest request) {
        return shipping.book(id, request);
    }

    @PostMapping("/api/shipments/{id}/book-manual")
    public ShippingDtos.ShipmentShippingResponse bookManual(
            @PathVariable UUID id, @Valid @RequestBody ShippingDtos.ManualBookRequest request) {
        return shipping.bookManual(id, request);
    }

    @PostMapping("/api/shipments/{id}/cancel-booking")
    public ShippingDtos.ShipmentShippingResponse cancelBooking(@PathVariable UUID id) {
        return shipping.cancelBooking(id);
    }

    @PostMapping("/api/shipments/{id}/labels")
    public ShippingDtos.LabelResponse generateLabel(@PathVariable UUID id) {
        return shipping.generateLabel(id);
    }

    @GetMapping("/api/shipments/{id}/labels")
    public List<ShippingDtos.LabelResponse> listLabels(@PathVariable UUID id) {
        return shipping.listLabels(id);
    }

    @GetMapping("/api/shipping-labels/{id}/download")
    public ResponseEntity<byte[]> downloadLabel(@PathVariable UUID id) {
        byte[] bytes = shipping.downloadLabel(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"shipping-label.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/api/shipments/{id}/tracking")
    public List<ShippingDtos.TrackingEventResponse> listTracking(@PathVariable UUID id) {
        return shipping.listTracking(id);
    }

    @PostMapping("/api/shipments/{id}/tracking")
    public ShippingDtos.TrackingEventResponse addManualTracking(
            @PathVariable UUID id, @Valid @RequestBody ShippingDtos.ManualTrackingRequest request) {
        return shipping.addManualTracking(id, request);
    }

    @PostMapping("/api/shipments/{id}/tracking/sync")
    public List<ShippingDtos.TrackingEventResponse> syncTracking(@PathVariable UUID id) {
        return shipping.syncTracking(id);
    }

    @PostMapping("/api/shipping/webhooks/mock")
    public List<ShippingDtos.TrackingEventResponse> mockWebhook(
            @Valid @RequestBody ShippingDtos.MockWebhookRequest request) {
        return shipping.ingestMockWebhook(request);
    }
}
