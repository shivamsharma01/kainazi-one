package com.kainazi.one.shipping;

import com.kainazi.one.fulfillment.Shipment;
import com.kainazi.one.fulfillment.ShipmentRepository;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Commits booking audit / failure / success rows independently of outer rollbacks. */
@Service
public class ShippingBookingTx {

    private final ShipmentRepository shipments;
    private final ShippingProviderRequestRepository providerRequests;
    private final ShipmentTrackingEventRepository trackingEvents;

    public ShippingBookingTx(
            ShipmentRepository shipments,
            ShippingProviderRequestRepository providerRequests,
            ShipmentTrackingEventRepository trackingEvents) {
        this.shipments = shipments;
        this.providerRequests = providerRequests;
        this.trackingEvents = trackingEvents;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ShippingProviderRequest saveRequest(ShippingProviderRequest request) {
        return providerRequests.save(request);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markBookingFailure(UUID shipmentId, UUID requestId, String error) {
        Instant now = Instant.now();
        Shipment shipment = shipments
                .findByIdAndTenantId(shipmentId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipment not found"));
        shipment.applyBookingFailure(error, now);
        shipments.save(shipment);
        ShippingProviderRequest audit = providerRequests
                .findById(requestId)
                .orElseThrow(() -> new ApiException(500, "Missing shipping provider request"));
        audit.markFailure(error, now);
        providerRequests.save(audit);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markBookingPending(UUID shipmentId, UUID courierConfigId, String providerCode) {
        Shipment shipment = shipments
                .findByIdAndTenantId(shipmentId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipment not found"));
        shipment.markBookingPending(courierConfigId, providerCode, Instant.now());
        shipments.save(shipment);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Shipment markBookingSuccess(
            UUID shipmentId,
            UUID requestId,
            UUID courierConfigId,
            String providerCode,
            String providerBookingReference,
            String trackingNumber,
            String carrierName) {
        Instant now = Instant.now();
        Shipment shipment = shipments
                .findByIdAndTenantId(shipmentId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipment not found"));
        shipment.applyBookingSuccess(
                courierConfigId, providerCode, providerBookingReference, trackingNumber, carrierName, now);
        shipments.save(shipment);
        ShippingProviderRequest audit = providerRequests
                .findById(requestId)
                .orElseThrow(() -> new ApiException(500, "Missing shipping provider request"));
        audit.markSuccess("booked:" + trackingNumber, now);
        providerRequests.save(audit);
        trackingEvents.save(new ShipmentTrackingEvent(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipment.getId(),
                "book-" + shipment.getId() + "-v" + shipment.getBookingVersion(),
                "BOOKED",
                TrackingStatus.BOOKED,
                "Shipment booked with " + providerCode,
                null,
                now,
                now,
                TrackingEventSource.API,
                null));
        return shipment;
    }
}
