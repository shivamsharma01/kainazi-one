package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.AuthResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.FulfillmentUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InventoryUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.OutboundResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.ShipmentUpdate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Extension point for a real marketplace. Declares intended capabilities but does not
 * call production APIs until official contracts and credentials are available.
 */
abstract class StubMarketplaceAdapter implements MarketplaceAdapter {

    private final ChannelType code;
    private final MarketplaceAuthType authType;
    private final Set<MarketplaceCapability> capabilities;

    protected StubMarketplaceAdapter(
            ChannelType code, MarketplaceAuthType authType, Set<MarketplaceCapability> capabilities) {
        this.code = code;
        this.authType = authType;
        this.capabilities = EnumSet.copyOf(capabilities);
    }

    @Override
    public ChannelType marketplaceCode() {
        return code;
    }

    @Override
    public String integrationVersion() {
        return "stub-0";
    }

    @Override
    public MarketplaceAuthType authenticationType() {
        return authType;
    }

    @Override
    public Set<MarketplaceCapability> capabilities() {
        return capabilities;
    }

    @Override
    public AuthResult authenticate(String credentialsJson) {
        return new AuthResult(
                false,
                null,
                "NOT_IMPLEMENTED",
                code + " authentication requires an official API contract");
    }

    @Override
    public List<NormalizedOrder> fetchOrders(String credentialsJson) {
        throw notImplemented("fetchOrders");
    }

    @Override
    public NormalizedOrder fetchOrderDetail(String credentialsJson, String externalOrderId) {
        throw notImplemented("fetchOrderDetail");
    }

    @Override
    public OutboundResult pushInventory(String credentialsJson, List<InventoryUpdate> updates) {
        return notReady("pushInventory");
    }

    @Override
    public OutboundResult pushFulfillment(String credentialsJson, FulfillmentUpdate update) {
        return notReady("pushFulfillment");
    }

    @Override
    public OutboundResult pushShipment(String credentialsJson, ShipmentUpdate update) {
        return notReady("pushShipment");
    }

    private UnsupportedOperationException notImplemented(String operation) {
        return new UnsupportedOperationException(
                code + " adapter does not implement " + operation + " yet; official API contract required");
    }

    private OutboundResult notReady(String operation) {
        return new OutboundResult(
                false,
                false,
                "NOT_IMPLEMENTED",
                code + " " + operation + " requires an official API contract");
    }
}
