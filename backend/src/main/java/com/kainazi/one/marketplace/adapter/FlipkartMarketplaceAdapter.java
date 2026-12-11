package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import java.util.EnumSet;
import org.springframework.stereotype.Component;

@Component
public class FlipkartMarketplaceAdapter extends StubMarketplaceAdapter {

    public FlipkartMarketplaceAdapter() {
        super(
                ChannelType.FLIPKART,
                MarketplaceAuthType.API_KEY,
                EnumSet.of(
                        MarketplaceCapability.AUTHENTICATE,
                        MarketplaceCapability.FETCH_ORDERS,
                        MarketplaceCapability.FETCH_ORDER_DETAIL,
                        MarketplaceCapability.PUSH_INVENTORY,
                        MarketplaceCapability.PUSH_FULFILLMENT,
                        MarketplaceCapability.PUSH_SHIPMENT,
                        MarketplaceCapability.WEBHOOK_EVENTS));
    }
}
