package com.kainazi.one.shipping;

import com.kainazi.one.fulfillment.FulfillmentDtos;
import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.fulfillment.Shipment;
import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.shipping.provider.CourierCommands.CourierBookingCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierBookingResult;
import com.kainazi.one.shipping.provider.CourierCommands.CourierCancelCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierLabelCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierLabelResult;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackingUpdate;
import com.kainazi.one.shipping.provider.CourierCommands.CourierWebhookPayload;
import com.kainazi.one.shipping.provider.CourierProvider;
import com.kainazi.one.shipping.provider.CourierProviderRegistry;
import com.kainazi.one.shipping.provider.MockCourierProvider;
import com.kainazi.one.storage.LabelStorage;
import com.kainazi.one.orderops.OrderExceptionService;
import com.kainazi.one.orderops.OrderExceptionType;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShippingService {

    private static final Logger log = LoggerFactory.getLogger(ShippingService.class);
    private static final int MAX_LABEL_BYTES = 5 * 1024 * 1024;

    private final FulfillmentService fulfillments;
    private final OrderService orders;
    private final CourierConfigService courierConfigs;
    private final CourierProviderRegistry providers;
    private final MockCourierProvider mockCourierProvider;
    private final ShippingProviderRequestRepository providerRequests;
    private final ShipmentLabelRepository labels;
    private final ShipmentTrackingEventRepository trackingEvents;
    private final LabelStorage labelStorage;
    private final ShippingBookingTx bookingTx;
    private final OrderExceptionService exceptions;

    public ShippingService(
            FulfillmentService fulfillments,
            OrderService orders,
            CourierConfigService courierConfigs,
            CourierProviderRegistry providers,
            MockCourierProvider mockCourierProvider,
            ShippingProviderRequestRepository providerRequests,
            ShipmentLabelRepository labels,
            ShipmentTrackingEventRepository trackingEvents,
            LabelStorage labelStorage,
            ShippingBookingTx bookingTx,
            @Lazy OrderExceptionService exceptions) {
        this.fulfillments = fulfillments;
        this.orders = orders;
        this.courierConfigs = courierConfigs;
        this.providers = providers;
        this.mockCourierProvider = mockCourierProvider;
        this.providerRequests = providerRequests;
        this.labels = labels;
        this.trackingEvents = trackingEvents;
        this.labelStorage = labelStorage;
        this.bookingTx = bookingTx;
        this.exceptions = exceptions;
    }

    @Transactional(readOnly = true)
    public ShippingDtos.ShipmentShippingResponse getShipment(UUID shipmentId) {
        Shipment shipment = requireShipment(shipmentId);
        return toDetail(shipment);
    }

    /**
     * Books a shipment. Booking failure rows are committed via {@link ShippingBookingTx} so they survive
     * the ApiException rollback. Idempotency keys are scoped as {@code ship:{shipmentId}:{clientKey}}.
     */
    public ShippingDtos.ShipmentShippingResponse book(UUID shipmentId, ShippingDtos.BookShipmentRequest request) {
        Shipment shipment = requireShipment(shipmentId);
        String idempotencyKey = shipmentScopedKey(shipmentId, request.idempotencyKey(), "book");
        Optional<ShippingProviderRequest> existing = providerRequests.findByTenantIdAndOperationAndIdempotencyKey(
                TenantContext.tenantId(), ShippingOperation.BOOK, idempotencyKey);
        if (existing.isPresent() && existing.get().isSuccess()) {
            if (!existing.get().getShipmentId().equals(shipmentId)) {
                throw new ApiException(409, "Idempotency key is bound to a different shipment");
            }
            return toDetail(requireShipment(shipmentId));
        }

        requireBookable(shipment);
        CourierConfiguration config = courierConfigs.requireActive(request.courierConfigId());
        CourierProvider provider = providers.require(config.getProviderCode());
        if (!provider.supports(CourierCapability.BOOK)) {
            throw new ApiException(400, "Provider does not support booking");
        }
        if (config.getProviderCode() == CourierProviderCode.MANUAL) {
            throw new ApiException(400, "Use manual booking for MANUAL provider");
        }

        bookingTx.markBookingPending(shipmentId, config.getId(), config.getProviderCode().name());

        ShippingProviderRequest audit = existing.orElseGet(() -> bookingTx.saveRequest(new ShippingProviderRequest(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                config.getId(),
                config.getProviderCode().name(),
                ShippingOperation.BOOK,
                idempotencyKey,
                "book",
                Instant.now())));

        FulfillmentDtos.FulfillmentResponse fulfillment = fulfillments.get(shipment.getFulfillmentId());
        OrderDtos.OrderResponse order = orders.get(fulfillment.orderId());
        String credentials = courierConfigs.decryptCredentials(config);

        CourierBookingResult result;
        try {
            result = provider.book(new CourierBookingCommand(
                    TenantContext.tenantId(),
                    shipment.getId(),
                    shipment.getShipmentReference(),
                    request.serviceLevel(),
                    order.customerName(),
                    order.shippingAddress().line1(),
                    order.shippingAddress().city(),
                    order.shippingAddress().state(),
                    order.shippingAddress().postalCode(),
                    order.shippingAddress().country(),
                    credentials));
        } catch (RuntimeException ex) {
            String err = safeError(ex.getMessage());
            log.warn("Courier booking failed shipmentId={} error={}", shipmentId, err);
            bookingTx.markBookingFailure(shipmentId, audit.getId(), err);
            exceptions.ensureOpenForSource(
                    OrderExceptionType.FULFILLMENT_FAILED,
                    fulfillment.orderId(),
                    null,
                    "ship-book:" + shipmentId,
                    "Courier booking failed: " + err);
            throw new ApiException(502, "Courier booking failed");
        }

        if (!result.success()) {
            String err = safeError(result.errorMessage());
            log.warn("Courier booking refused shipmentId={} error={}", shipmentId, err);
            bookingTx.markBookingFailure(shipmentId, audit.getId(), err);
            exceptions.ensureOpenForSource(
                    OrderExceptionType.FULFILLMENT_FAILED,
                    fulfillment.orderId(),
                    null,
                    "ship-book:" + shipmentId,
                    "Courier booking failed: " + err);
            throw new ApiException(502, result.errorMessage() == null ? "Courier booking failed" : result.errorMessage());
        }

        bookingTx.markBookingSuccess(
                shipmentId,
                audit.getId(),
                config.getId(),
                config.getProviderCode().name(),
                result.providerBookingReference(),
                result.trackingNumber(),
                result.carrierName());
        return toDetail(requireShipment(shipmentId));
    }

    @Transactional
    public ShippingDtos.ShipmentShippingResponse bookManual(UUID shipmentId, ShippingDtos.ManualBookRequest request) {
        Shipment shipment = requireShipment(shipmentId);
        String idempotencyKey = shipmentScopedKey(shipmentId, request.idempotencyKey(), "manual");
        Optional<ShippingProviderRequest> existing = providerRequests.findByTenantIdAndOperationAndIdempotencyKey(
                TenantContext.tenantId(), ShippingOperation.BOOK, idempotencyKey);
        if (existing.isPresent() && existing.get().isSuccess()) {
            if (!existing.get().getShipmentId().equals(shipmentId)) {
                throw new ApiException(409, "Idempotency key is bound to a different shipment");
            }
            return toDetail(shipment);
        }
        requireBookable(shipment);

        Instant now = Instant.now();
        ShippingProviderRequest audit = existing.orElseGet(() -> providerRequests.save(new ShippingProviderRequest(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                null,
                CourierProviderCode.MANUAL.name(),
                ShippingOperation.BOOK,
                idempotencyKey,
                "manual-book",
                now)));

        shipment.applyManualBooking(request.trackingNumber().trim(), blankToNull(request.carrierName()), now);
        fulfillments.saveShipment(shipment);
        audit.markSuccess("manual:" + request.trackingNumber().trim(), now);
        providerRequests.save(audit);
        recordTracking(
                shipment,
                "manual-book-" + shipment.getId() + "-v" + shipment.getBookingVersion(),
                "BOOKED",
                TrackingStatus.BOOKED,
                "Manual AWB assigned",
                null,
                now,
                TrackingEventSource.MANUAL,
                TenantContext.userId());
        return toDetail(shipment);
    }

    public ShippingDtos.ShipmentShippingResponse cancelBooking(UUID shipmentId) {
        Shipment shipment = requireShipment(shipmentId);
        if ("DELIVERED".equalsIgnoreCase(shipment.getStatus())) {
            throw new ApiException(409, "Cannot cancel booking after delivery");
        }
        if (!"BOOKED".equals(shipment.getBookingStatus()) && !"FAILED".equals(shipment.getBookingStatus())) {
            throw new ApiException(409, "Shipment booking cannot be cancelled in status " + shipment.getBookingStatus());
        }
        String idempotencyKey = shipmentScopedKey(shipmentId, "cancel", "cancel");
        Optional<ShippingProviderRequest> existing = providerRequests.findByTenantIdAndOperationAndIdempotencyKey(
                TenantContext.tenantId(), ShippingOperation.CANCEL, idempotencyKey);
        if (existing.isPresent() && existing.get().isSuccess()) {
            return toDetail(requireShipment(shipmentId));
        }
        ShippingProviderRequest audit = existing.orElseGet(() -> bookingTx.saveRequest(new ShippingProviderRequest(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                shipment.getCourierConfigId(),
                shipment.getProviderCode() == null ? "NONE" : shipment.getProviderCode(),
                ShippingOperation.CANCEL,
                idempotencyKey,
                "cancel",
                Instant.now())));

        if ("BOOKED".equals(shipment.getBookingStatus()) && shipment.getProviderCode() != null) {
            CourierProviderCode code = CourierProviderCode.valueOf(shipment.getProviderCode());
            CourierProvider provider = providers.require(code);
            if (provider.supports(CourierCapability.CANCEL) && shipment.getCourierConfigId() != null) {
                CourierConfiguration config = courierConfigs.requireActive(shipment.getCourierConfigId());
                try {
                    provider.cancel(new CourierCancelCommand(
                            TenantContext.tenantId(),
                            shipment.getId(),
                            shipment.getProviderBookingReference(),
                            shipment.getTrackingNumber(),
                            courierConfigs.decryptCredentials(config)));
                } catch (RuntimeException ex) {
                    String err = safeError(ex.getMessage());
                    log.warn("Courier cancellation failed shipmentId={} error={}", shipmentId, err);
                    bookingTx.markProviderOpFailure(shipmentId, audit.getId(), err);
                    throw new ApiException(502, "Courier cancellation failed");
                }
            }
        }
        return toDetail(bookingTx.persistCancelSuccess(shipmentId, audit.getId()));
    }

    public ShippingDtos.LabelResponse generateLabel(UUID shipmentId) {
        Shipment shipment = requireShipment(shipmentId);
        if (!"BOOKED".equals(shipment.getBookingStatus())) {
            throw new ApiException(409, "Labels can only be generated for booked shipments");
        }
        if (shipment.getProviderCode() == null) {
            throw new ApiException(409, "Shipment has no courier provider");
        }
        Optional<ShipmentLabel> existingForBooking = labels.findFirstByTenantIdAndShipmentIdAndBookingVersionOrderByCreatedAtDesc(
                TenantContext.tenantId(), shipmentId, shipment.getBookingVersion());
        if (existingForBooking.isPresent()) {
            return toLabel(existingForBooking.get());
        }
        CourierProviderCode code = CourierProviderCode.valueOf(shipment.getProviderCode());
        CourierProvider provider = providers.require(code);
        if (!provider.supports(CourierCapability.LABEL)) {
            throw new ApiException(400, "Provider does not support label generation");
        }
        String credentials = null;
        UUID configId = shipment.getCourierConfigId();
        if (configId != null) {
            credentials = courierConfigs.decryptCredentials(courierConfigs.requireActive(configId));
        }
        String idempotencyKey = shipmentScopedKey(
                shipmentId, "label-v" + shipment.getBookingVersion(), "label");
        Optional<ShippingProviderRequest> existing = providerRequests.findByTenantIdAndOperationAndIdempotencyKey(
                TenantContext.tenantId(), ShippingOperation.LABEL, idempotencyKey);
        if (existing.isPresent() && existing.get().isSuccess()) {
            Optional<ShipmentLabel> replay = labels.findFirstByTenantIdAndShipmentIdAndBookingVersionOrderByCreatedAtDesc(
                    TenantContext.tenantId(), shipmentId, shipment.getBookingVersion());
            if (replay.isPresent()) {
                return toLabel(replay.get());
            }
        }
        ShippingProviderRequest audit = existing.orElseGet(() -> bookingTx.saveRequest(new ShippingProviderRequest(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                configId,
                shipment.getProviderCode(),
                ShippingOperation.LABEL,
                idempotencyKey,
                "label",
                Instant.now())));

        CourierLabelResult result;
        try {
            result = provider.generateLabel(new CourierLabelCommand(
                    TenantContext.tenantId(),
                    shipment.getId(),
                    shipment.getProviderBookingReference(),
                    shipment.getTrackingNumber(),
                    credentials));
        } catch (RuntimeException ex) {
            String err = safeError(ex.getMessage());
            log.warn("Label generation failed shipmentId={} error={}", shipmentId, err);
            bookingTx.markProviderOpFailure(shipmentId, audit.getId(), err);
            throw new ApiException(502, "Label generation failed");
        }
        if (!result.success() || result.pdfBytes() == null) {
            String err = safeError(result.errorMessage() == null ? "Label generation failed" : result.errorMessage());
            log.warn("Label generation refused shipmentId={} error={}", shipmentId, err);
            bookingTx.markProviderOpFailure(shipmentId, audit.getId(), err);
            throw new ApiException(502, result.errorMessage() == null ? "Label generation failed" : result.errorMessage());
        }
        validatePdf(result.pdfBytes());
        String storageKey = UUID.randomUUID().toString().replace("-", "") + ".pdf";
        labelStorage.store(TenantContext.tenantId(), storageKey, result.pdfBytes());
        ShipmentLabel label = bookingTx.persistLabel(
                shipment.getId(),
                audit.getId(),
                "application/pdf",
                result.fileName() == null ? storageKey : result.fileName(),
                storageKey,
                result.pdfBytes().length,
                shipment.getProviderCode(),
                shipment.getBookingVersion());
        return toLabel(label);
    }

    @Transactional(readOnly = true)
    public List<ShippingDtos.LabelResponse> listLabels(UUID shipmentId) {
        requireShipment(shipmentId);
        return labels.findByShipmentIdAndTenantIdOrderByCreatedAtDesc(shipmentId, TenantContext.tenantId()).stream()
                .map(this::toLabel)
                .toList();
    }

    @Transactional(readOnly = true)
    public byte[] downloadLabel(UUID labelId) {
        ShipmentLabel label = labels.findByIdAndTenantId(labelId, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Shipping label not found"));
        return labelStorage.load(TenantContext.tenantId(), label.getStorageKey());
    }

    @Transactional(readOnly = true)
    public List<ShippingDtos.TrackingEventResponse> listTracking(UUID shipmentId) {
        requireShipment(shipmentId);
        return trackingEvents
                .findByShipmentIdAndTenantIdOrderByEventAtAsc(shipmentId, TenantContext.tenantId())
                .stream()
                .map(this::toTracking)
                .toList();
    }

    @Transactional
    public ShippingDtos.TrackingEventResponse addManualTracking(
            UUID shipmentId, ShippingDtos.ManualTrackingRequest request) {
        Shipment shipment = requireShipment(shipmentId);
        Instant eventAt = request.eventAt() == null ? Instant.now() : request.eventAt();
        ShipmentTrackingEvent event = recordTracking(
                shipment,
                null,
                request.status().name(),
                request.status(),
                blankToNull(request.description()),
                blankToNull(request.location()),
                eventAt,
                TrackingEventSource.MANUAL,
                TenantContext.userId());
        applyLogisticsFromTracking(shipment, request.status(), Instant.now());
        return toTracking(event);
    }

    public List<ShippingDtos.TrackingEventResponse> syncTracking(UUID shipmentId) {
        Shipment shipment = requireShipment(shipmentId);
        if (shipment.getProviderCode() == null) {
            throw new ApiException(409, "Shipment has no courier provider");
        }
        CourierProviderCode code = CourierProviderCode.valueOf(shipment.getProviderCode());
        CourierProvider provider = providers.require(code);
        if (!provider.supports(CourierCapability.TRACK)) {
            throw new ApiException(400, "Provider does not support tracking sync");
        }
        String credentials = null;
        UUID configId = shipment.getCourierConfigId();
        if (configId != null) {
            credentials = courierConfigs.decryptCredentials(courierConfigs.requireActive(configId));
        }
        String idempotencyKey = shipmentScopedKey(shipmentId, "track-" + Instant.now().toEpochMilli(), "track");
        ShippingProviderRequest audit = bookingTx.saveRequest(new ShippingProviderRequest(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipmentId,
                configId,
                shipment.getProviderCode(),
                ShippingOperation.TRACK,
                idempotencyKey,
                "track",
                Instant.now()));
        List<CourierTrackingUpdate> updates;
        try {
            updates = provider.fetchTracking(new CourierTrackCommand(
                    TenantContext.tenantId(),
                    shipment.getId(),
                    shipment.getProviderBookingReference(),
                    shipment.getTrackingNumber(),
                    credentials));
        } catch (RuntimeException ex) {
            String err = safeError(ex.getMessage());
            log.warn("Tracking sync failed shipmentId={} error={}", shipmentId, err);
            bookingTx.markProviderOpFailure(shipmentId, audit.getId(), err);
            throw new ApiException(502, "Tracking sync failed");
        }
        bookingTx.persistTrackingUpdates(shipmentId, audit.getId(), updates, TrackingEventSource.API);
        return listTracking(shipmentId);
    }

    @Transactional
    public List<ShippingDtos.TrackingEventResponse> ingestMockWebhook(ShippingDtos.MockWebhookRequest request) {
        CourierWebhookPayload payload = mockCourierProvider.parseWebhook(request);
        if (!payload.tenantId().equals(TenantContext.tenantId())) {
            throw new ApiException(404, "Shipment not found");
        }
        Shipment shipment = requireShipment(payload.shipmentId());
        for (CourierTrackingUpdate update : payload.events()) {
            upsertTracking(shipment, update, TrackingEventSource.WEBHOOK);
        }
        return listTracking(shipment.getId());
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

    private ShipmentTrackingEvent recordTracking(
            Shipment shipment,
            String providerEventId,
            String providerStatus,
            TrackingStatus status,
            String description,
            String location,
            Instant eventAt,
            TrackingEventSource source,
            UUID userId) {
        ShipmentTrackingEvent event = trackingEvents.save(new ShipmentTrackingEvent(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                shipment.getId(),
                providerEventId,
                providerStatus,
                status,
                description,
                location,
                eventAt,
                Instant.now(),
                source,
                userId));
        return event;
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
        // Keep raw history; only advance derived logistics status monotonically.
        if (!ShipmentStatusRank.mayAdvance(shipment.getStatus(), status)) {
            return;
        }
        // Do not reopen a cancelled booking via stale tracking.
        if ("CANCELLED".equals(shipment.getBookingStatus())
                && status != TrackingStatus.CANCELLED
                && status != TrackingStatus.UNKNOWN) {
            return;
        }
        shipment.applyLogisticsStatus(mapped, at);
        fulfillments.saveShipment(shipment);
    }

    private void requireBookable(Shipment shipment) {
        if ("DELIVERED".equalsIgnoreCase(shipment.getStatus())) {
            throw new ApiException(409, "Cannot book a delivered shipment");
        }
        String booking = shipment.getBookingStatus();
        // NOT_BOOKED / FAILED / CANCELLED may be (re)booked; BOOKED and PENDING may not.
        if (!"NOT_BOOKED".equals(booking) && !"FAILED".equals(booking) && !"CANCELLED".equals(booking)) {
            throw new ApiException(409, "Shipment is not eligible for booking in status " + booking);
        }
    }

    /** Idempotency keys are always shipment-scoped to prevent cross-shipment replay. */
    private String shipmentScopedKey(UUID shipmentId, String clientKey, String prefix) {
        String raw = normalizeIdempotency(clientKey, prefix + "-" + shipmentId);
        String scoped = "ship:" + shipmentId + ":" + raw;
        return scoped.length() > 120 ? scoped.substring(0, 120) : scoped;
    }

    private Shipment requireShipment(UUID id) {
        return fulfillments.requireShipment(id);
    }

    private void validatePdf(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_LABEL_BYTES) {
            throw new ApiException(400, "Label must be a PDF up to 5MB");
        }
        if (bytes.length < 4 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F') {
            throw new ApiException(400, "Label must be a PDF");
        }
    }

    private TrackingStatus parseTrackingStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return TrackingStatus.UNKNOWN;
        }
        try {
            return TrackingStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return TrackingStatus.UNKNOWN;
        }
    }

    private String normalizeIdempotency(String key, String fallback) {
        if (key == null || key.isBlank()) {
            return fallback;
        }
        return key.trim();
    }

    private String safeError(String message) {
        if (message == null || message.isBlank()) {
            return "Courier provider error";
        }
        String trimmed = message.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private ShippingDtos.ShipmentShippingResponse toDetail(Shipment shipment) {
        return new ShippingDtos.ShipmentShippingResponse(
                shipment.getId(),
                shipment.getFulfillmentId(),
                shipment.getPackageId(),
                shipment.getShipmentReference(),
                shipment.getCarrierName(),
                shipment.getTrackingNumber(),
                shipment.getStatus(),
                shipment.getBookingStatus(),
                shipment.getCourierConfigId(),
                shipment.getProviderCode(),
                shipment.getProviderBookingReference(),
                shipment.getBookedAt(),
                shipment.getBookingError(),
                shipment.getDispatchedAt(),
                shipment.getCreatedAt(),
                shipment.getUpdatedAt(),
                labels.findByShipmentIdAndTenantIdOrderByCreatedAtDesc(shipment.getId(), shipment.getTenantId()).stream()
                        .map(this::toLabel)
                        .toList(),
                trackingEvents
                        .findByShipmentIdAndTenantIdOrderByEventAtAsc(shipment.getId(), shipment.getTenantId())
                        .stream()
                        .map(this::toTracking)
                        .toList());
    }

    private ShippingDtos.LabelResponse toLabel(ShipmentLabel label) {
        return new ShippingDtos.LabelResponse(
                label.getId(),
                label.getShipmentId(),
                label.getContentType(),
                label.getFileName(),
                label.getByteSize(),
                label.getProviderCode(),
                label.getCreatedAt());
    }

    private ShippingDtos.TrackingEventResponse toTracking(ShipmentTrackingEvent event) {
        return new ShippingDtos.TrackingEventResponse(
                event.getId(),
                event.getShipmentId(),
                event.getProviderEventId(),
                event.getProviderStatus(),
                event.getStatus(),
                event.getDescription(),
                event.getLocation(),
                event.getEventAt(),
                event.getReceivedAt(),
                event.getSource());
    }
}
