package com.kainazi.one.shipping.provider;

import com.kainazi.one.shipping.CourierCapability;
import com.kainazi.one.shipping.CourierProviderCode;
import com.kainazi.one.shipping.provider.CourierCommands.CourierBookingCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierBookingResult;
import com.kainazi.one.shipping.provider.CourierCommands.CourierCancelCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierLabelCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierLabelResult;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackCommand;
import com.kainazi.one.shipping.provider.CourierCommands.CourierTrackingUpdate;
import com.kainazi.one.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class ManualCourierProvider implements CourierProvider {

    @Override
    public CourierProviderCode code() {
        return CourierProviderCode.MANUAL;
    }

    @Override
    public Set<CourierCapability> capabilities() {
        return EnumSet.of(CourierCapability.BOOK, CourierCapability.CANCEL, CourierCapability.LABEL, CourierCapability.TRACK);
    }

    @Override
    public CourierBookingResult book(CourierBookingCommand command) {
        // Manual bookings are applied by ShippingService with user-supplied AWB.
        return new CourierBookingResult(false, null, null, null, "Use manual booking endpoint for MANUAL provider");
    }

    @Override
    public void cancel(CourierCancelCommand command) {
        // No remote call; ShippingService updates local booking state.
    }

    @Override
    public CourierLabelResult generateLabel(CourierLabelCommand command) {
        String tracking = command.trackingNumber() == null ? "PENDING" : command.trackingNumber();
        String body = "%PDF-1.4\n% Manual shipping label for " + tracking + "\ntrailer\n%%EOF\n";
        return new CourierLabelResult(
                true, body.getBytes(StandardCharsets.US_ASCII), "manual-" + command.shipmentId() + ".pdf", null);
    }

    @Override
    public List<CourierTrackingUpdate> fetchTracking(CourierTrackCommand command) {
        throw new ApiException(400, "MANUAL provider does not poll tracking; add events manually");
    }
}
