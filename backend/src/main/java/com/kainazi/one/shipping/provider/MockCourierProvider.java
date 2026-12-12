package com.kainazi.one.shipping.provider;

import com.kainazi.one.shipping.CourierCapability;
import com.kainazi.one.shipping.CourierProviderCode;
import com.kainazi.one.shipping.TrackingStatus;
import com.kainazi.one.shipping.provider.CourierCommands.CourierBookingCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierBookingResult;
import com.kainazi.one.shipping.provider.CourierCommands.CourierCancelCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierLabelCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierLabelResult;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackingUpdate;
import com.kainazi.one.shipping.provider.CourierCommands.CourierWebhookPayload;
import com.kainazi.one.shipping.ShippingDtos;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class MockCourierProvider implements CourierProvider {

    @Override
    public CourierProviderCode code() {
        return CourierProviderCode.MOCK;
    }

    @Override
    public Set<CourierCapability> capabilities() {
        return EnumSet.of(
                CourierCapability.SERVICEABILITY,
                CourierCapability.BOOK,
                CourierCapability.CANCEL,
                CourierCapability.LABEL,
                CourierCapability.TRACK,
                CourierCapability.WEBHOOK);
    }

    @Override
    public CourierBookingResult book(CourierBookingCommand command) {
        if (command.credentialsJson() != null && command.credentialsJson().contains("\"failBook\":true")) {
            return new CourierBookingResult(false, null, null, null, "Mock courier refused booking");
        }
        String awb = "MOCK-" + command.shipmentId().toString().substring(0, 8).toUpperCase();
        return new CourierBookingResult(true, "MOCK-BOOK-" + command.shipmentReference(), awb, "Mock Courier", null);
    }

    @Override
    public void cancel(CourierCancelCommand command) {
        // Always succeeds for foundation tests.
    }

    @Override
    public CourierLabelResult generateLabel(CourierLabelCommand command) {
        String tracking = command.trackingNumber() == null ? "MOCK" : command.trackingNumber();
        String body = "%PDF-1.4\n% MOCK LABEL — not a real courier document\n% AWB " + tracking + "\ntrailer\n%%EOF\n";
        return new CourierLabelResult(
                true, body.getBytes(StandardCharsets.US_ASCII), "mock-" + command.shipmentId() + ".pdf", null);
    }

    @Override
    public List<CourierTrackingUpdate> fetchTracking(CourierTrackCommand command) {
        Instant now = Instant.now();
        return List.of(
                new CourierTrackingUpdate(
                        "mock-booked-" + command.shipmentId(),
                        "BOOKED",
                        TrackingStatus.BOOKED.name(),
                        "Mock booking confirmed",
                        "Origin Hub",
                        now.minusSeconds(3600)),
                new CourierTrackingUpdate(
                        "mock-transit-" + command.shipmentId(),
                        "IN_TRANSIT",
                        TrackingStatus.IN_TRANSIT.name(),
                        "Mock package in transit",
                        "Sort Center",
                        now.minusSeconds(600)));
    }

    public CourierWebhookPayload parseWebhook(ShippingDtos.MockWebhookRequest request) {
        List<CourierTrackingUpdate> events = new ArrayList<>();
        for (ShippingDtos.MockWebhookEvent event : request.events()) {
            events.add(new CourierTrackingUpdate(
                    event.providerEventId(),
                    event.providerStatus(),
                    event.status() == null ? TrackingStatus.UNKNOWN.name() : event.status(),
                    event.description(),
                    event.location(),
                    event.eventAt() == null ? Instant.now() : event.eventAt()));
        }
        return new CourierWebhookPayload(request.tenantId(), request.shipmentId(), events);
    }
}
