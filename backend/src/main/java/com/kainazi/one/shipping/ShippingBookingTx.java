package com.kainazi.one.shipping;

import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.fulfillment.Shipment;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackingUpdate;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Commits shipping audit / failure / success rows independently of outer rollbacks. */
@Service
public class ShippingBookingTx {

    private final FulfillmentService fulfillments;
    private final ShippingProviderRequestRepository providerRequests;
    private final ShipmentTrackingEventRepository trackingEvents;
    private final ShipmentLabelRepository labels;

    public ShippingBookingTx(
            FulfillmentService fulfillments,
            ShippingProviderRequestRepository providerRequests,
            ShipmentTrackingEventRepository trackingEvents,
            ShipmentLabelRepository labels) {
        this.fulfillments = fulfillments;
        this.providerRequests = providerRequests;
        this.trackingEvents = trackingEvents;
        this.labels = labels;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ShippingProviderRequest saveRequest(ShippingProviderRequest request) {
        return providerRequests.save(request);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markBookingFailure(UUID shipmentId, UUID requestId, String error) {
        Instant now = Instant.now();
        Shipment shipment = fulfillments.requireShipment(shipmentId);
        shipment.applyBookingFailure(error, now);
        fulfillments.saveShipment(shipment);
        markAuditFailure(requestId, error, now);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markProviderOpFailure(UUID shipmentId, UUID requestId, String error) {
        Instant now = Instant.now();
        Shipment shipment = fulfillments.requireShipment(shipmentId);
        shipment.recordProviderError(error, now);
        fulfillments.saveShipment(shipment);
        markAuditFailure(requestId, error, now);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markBookingPending(UUID shipmentId, UUID courierConfigId, String providerCode) {
        Shipment shipment = fulfillments.requireShipment(shipmentId);
        shipment.markBookingPending(courierConfigId, providerCode, Instant.now());
        fulfillments.saveShipment(shipment);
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
        Shipment shipment = fulfillments.requireShipment(shipmentId);
        shipment.applyBookingSuccess(
                courierConfigId, providerCode, providerBookingReference, trackingNumber, carrierName, now);
        fulfillments.saveShipment(shipment);
        markAuditSuccess(requestId, "booked:" + trackingNumber, now);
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

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Shipment persistCancelSuccess(UUID shipmentId, UUID requestId) {
        Instant now = Instant.now();
        Shipment shipment = fulfillments.requireShipment(shipmentId);
        if ("DELIVERED".equalsIgnoreCase(shipment.getStatus())) {
            throw new ApiException(409, "Cannot cancel booking after delivery");
        }
        if ("CANCELLED".equals(shipment.getBookingStatus())) {
            markAuditSuccess(requestId, "already-cancelled", now);
            return shipment;
        }
        shipment.cancelBooking(now);
        fulfillments.saveShipment(shipment);
        trackingEvents.save(new ShipmentTrackingEvent(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipment.getId(),
                "cancel-" + shipment.getId() + "-" + now.toEpochMilli(),
                "CANCELLED",
                TrackingStatus.CANCELLED,
                "Booking cancelled",
                null,
                now,
                now,
                TrackingEventSource.API,
                TenantContext.userId()));
        markAuditSuccess(requestId, "cancelled", now);
        return shipment;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ShipmentLabel persistLabel(
            UUID shipmentId,
            UUID requestId,
            String contentType,
            String fileName,
            String storageKey,
            int byteSize,
            String providerCode,
            int bookingVersion) {
        Instant now = Instant.now();
        Optional<ShipmentLabel> existing = labels.findFirstByTenantIdAndShipmentIdAndBookingVersionOrderByCreatedAtDesc(
                TenantContext.tenantId(), shipmentId, bookingVersion);
        if (existing.isPresent()) {
            markAuditSuccess(requestId, "label:" + existing.get().getId(), now);
            return existing.get();
        }
        ShipmentLabel label = labels.saveAndFlush(new ShipmentLabel(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                contentType,
                fileName,
                storageKey,
                byteSize,
                providerCode,
                bookingVersion,
                TenantContext.userId(),
                now));
        trackingEvents.save(new ShipmentTrackingEvent(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                "label-" + label.getId(),
                "LABEL_CREATED",
                TrackingStatus.LABEL_CREATED,
                "Shipping label created",
                null,
                now,
                now,
                TrackingEventSource.API,
                TenantContext.userId()));
        markAuditSuccess(requestId, "label:" + label.getId(), now);
        return label;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void persistTrackingUpdates(
            UUID shipmentId, UUID requestId, List<CourierTrackingUpdate> updates, TrackingEventSource source) {
        Shipment shipment = fulfillments.requireShipment(shipmentId);
        for (CourierTrackingUpdate update : updates) {
            upsertTracking(shipment, update, source);
        }
        markAuditSuccess(requestId, "tracked:" + updates.size(), Instant.now());
    }

    private void upsertTracking(Shipment shipment, CourierTrackingUpdate update, TrackingEventSource source) {
        TrackingStatus status = parseTrackingStatus(update.normalizedStatus());
        if (update.providerEventId() != null) {
            Optional<ShipmentTrackingEvent> existing = trackingEvents.findByTenantIdAndShipmentIdAndProviderEventId(
                    TenantContext.tenantId(), shipment.getId(), update.providerEventId());
            if (existing.isPresent()) {
                return;
            }
        }
        try {
            trackingEvents.saveAndFlush(new ShipmentTrackingEvent(
                    UUID.randomUUID(),
                    TenantContext.tenantId(),
                    shipment.getId(),
                    update.providerEventId(),
                    update.providerStatus(),
                    status,
                    update.description(),
                    update.location(),
                    update.eventAt() == null ? Instant.now() : update.eventAt(),
                    Instant.now(),
                    source,
                    null));
        } catch (DataIntegrityViolationException ignored) {
            return;
        }
        applyLogisticsFromTracking(shipment, status, Instant.now());
    }

    private void applyLogisticsFromTracking(Shipment shipment, TrackingStatus status, Instant at) {
        String mapped = switch (status) {
            case BOOKED, LABEL_CREATED -> "BOOKED";
            case PICKED_UP, IN_TRANSIT -> "IN_TRANSIT";
            case OUT_FOR_DELIVERY -> "OUT_FOR_DELIVERY";
            case DELIVERED -> "DELIVERED";
            case DELIVERY_FAILED -> "DELIVERY_FAILED";
            case RETURN_TO_ORIGIN -> "RETURN_TO_ORIGIN";
            case CANCELLED -> "CANCELLED";
            case UNKNOWN -> null;
        };
        if (mapped == null) {
            return;
        }
        if (!ShipmentStatusRank.mayAdvance(shipment.getStatus(), status)) {
            return;
        }
        if ("CANCELLED".equals(shipment.getBookingStatus())
                && status != TrackingStatus.CANCELLED
                && status != TrackingStatus.UNKNOWN) {
            return;
        }
        shipment.applyLogisticsStatus(mapped, at);
        fulfillments.saveShipment(shipment);
    }

    private TrackingStatus parseTrackingStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return TrackingStatus.UNKNOWN;
        }
        try {
            return TrackingStatus.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return TrackingStatus.UNKNOWN;
        }
    }

    private void markAuditFailure(UUID requestId, String error, Instant now) {
        ShippingProviderRequest audit = providerRequests
                .findById(requestId)
                .orElseThrow(() -> new ApiException(500, "Missing shipping provider request"));
        audit.markFailure(error, now);
        providerRequests.save(audit);
    }

    private void markAuditSuccess(UUID requestId, String payload, Instant now) {
        ShippingProviderRequest audit = providerRequests
                .findById(requestId)
                .orElseThrow(() -> new ApiException(500, "Missing shipping provider request"));
        audit.markSuccess(payload, now);
        providerRequests.save(audit);
    }
}
