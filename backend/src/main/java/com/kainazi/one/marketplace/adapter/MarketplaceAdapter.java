package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.AuthResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.FulfillmentUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InboundEventEnvelope;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InventoryUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.OutboundResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.ShipmentUpdate;
import java.util.List;
import java.util.Set;

public interface MarketplaceAdapter {

    ChannelType marketplaceCode();

    String integrationVersion();

    MarketplaceAuthType authenticationType();

    Set<MarketplaceCapability> capabilities();

    default boolean supports(MarketplaceCapability capability) {
        return capabilities().contains(capability);
    }

    AuthResult authenticate(String credentialsJson);

    default AuthResult refreshCredentials(String credentialsJson) {
        return new AuthResult(false, null, "UNSUPPORTED", "Credential refresh is not implemented for this adapter");
    }

    List<NormalizedOrder> fetchOrders(String credentialsJson);

    NormalizedOrder fetchOrderDetail(String credentialsJson, String externalOrderId);

    default OutboundResult acknowledgeOrder(String credentialsJson, String externalOrderId) {
        return new OutboundResult(false, false, "UNSUPPORTED", "Order acknowledgement is not implemented");
    }

    default List<InventoryUpdate> fetchInventory(String credentialsJson) {
        return List.of();
    }

    OutboundResult pushInventory(String credentialsJson, List<InventoryUpdate> updates);

    OutboundResult pushFulfillment(String credentialsJson, FulfillmentUpdate update);

    OutboundResult pushShipment(String credentialsJson, ShipmentUpdate update);

    /**
     * Validate webhook authenticity for this marketplace. Default rejects all payloads.
     * Real adapters must implement signature/HMAC checks against official contracts.
     */
    default boolean validateWebhook(String credentialsJson, String rawBody, String signatureHeader) {
        return false;
    }

    default InboundEventEnvelope parseWebhook(String rawBody) {
        throw new UnsupportedOperationException("Webhook parsing is not implemented for " + marketplaceCode());
    }
}
