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
import java.util.List;
import java.util.Set;

public interface CourierProvider {

    CourierProviderCode code();

    Set<CourierCapability> capabilities();

    default boolean supports(CourierCapability capability) {
        return capabilities().contains(capability);
    }

    CourierBookingResult book(CourierBookingCommand command);

    void cancel(CourierCancelCommand command);

    CourierLabelResult generateLabel(CourierLabelCommand command);

    List<CourierTrackingUpdate> fetchTracking(CourierTrackCommand command);
}
