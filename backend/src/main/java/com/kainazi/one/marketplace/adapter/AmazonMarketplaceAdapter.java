package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import java.util.EnumSet;
import org.springframework.stereotype.Component;

@Component
public class AmazonMarketplaceAdapter extends StubMarketplaceAdapter {

    public AmazonMarketplaceAdapter() {
        super(
                ChannelType.AMAZON,
                MarketplaceAuthType.OAUTH2,
                EnumSet.of(
                        MarketplaceCapability.AUTHENTICATE,
                        MarketplaceCapability.REFRESH_CREDENTIALS,
                        MarketplaceCapability.FETCH_ORDERS,
                        MarketplaceCapability.FETCH_ORDER_DETAIL,
                        MarketplaceCapability.PUSH_INVENTORY,
                        MarketplaceCapability.PUSH_FULFILLMENT,
                        MarketplaceCapability.PUSH_SHIPMENT,
                        MarketplaceCapability.FETCH_RETURNS,
                        MarketplaceCapability.WEBHOOK_EVENTS));
    }
}
