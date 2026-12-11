package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import com.kainazi.one.marketplace.MarketplaceDtos;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.AuthResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.FulfillmentUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InboundEventEnvelope;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InventoryUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedAddress;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrderItem;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.OutboundResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.ShipmentUpdate;
import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

@Component
public class MockMarketplaceAdapter implements MarketplaceAdapter {

    private final ConcurrentMap<String, NormalizedOrder> seededOrders = new ConcurrentHashMap<>();

    @Override
    public ChannelType marketplaceCode() {
        return ChannelType.MOCK;
    }

    @Override
    public String integrationVersion() {
        return "mock-1";
    }

    @Override
    public MarketplaceAuthType authenticationType() {
        return MarketplaceAuthType.API_KEY;
    }

    @Override
    public Set<MarketplaceCapability> capabilities() {
        return EnumSet.of(
                MarketplaceCapability.AUTHENTICATE,
                MarketplaceCapability.FETCH_ORDERS,
                MarketplaceCapability.FETCH_ORDER_DETAIL,
                MarketplaceCapability.ACKNOWLEDGE_ORDER,
                MarketplaceCapability.PUSH_INVENTORY,
                MarketplaceCapability.PUSH_FULFILLMENT,
                MarketplaceCapability.PUSH_SHIPMENT,
                MarketplaceCapability.WEBHOOK_EVENTS);
    }

    @Override
    public AuthResult authenticate(String credentialsJson) {
        if (credentialsJson == null || credentialsJson.isBlank() || !credentialsJson.contains("apiKey")) {
            return new AuthResult(false, null, "INVALID_CREDENTIALS", "MOCK credentials must include apiKey");
        }
        return new AuthResult(true, Instant.now().plusSeconds(3600), null, null);
    }

    public NormalizedOrder seedOrder(MarketplaceDtos.MockSeedOrderRequest request) {
        NormalizedOrder order = toNormalized(request);
        seededOrders.put(order.externalOrderId(), order);
        return order;
    }

    @Override
    public List<NormalizedOrder> fetchOrders(String credentialsJson) {
        requireAuth(credentialsJson);
        return new ArrayList<>(seededOrders.values());
    }

    @Override
    public NormalizedOrder fetchOrderDetail(String credentialsJson, String externalOrderId) {
        requireAuth(credentialsJson);
        NormalizedOrder order = seededOrders.get(externalOrderId);
        if (order == null) {
            throw new ApiException(404, "MOCK order not found: " + externalOrderId);
        }
        return order;
    }

    @Override
    public OutboundResult acknowledgeOrder(String credentialsJson, String externalOrderId) {
        requireAuth(credentialsJson);
        if (!seededOrders.containsKey(externalOrderId)) {
            return new OutboundResult(false, false, "NOT_FOUND", "MOCK order not found");
        }
        return new OutboundResult(true, false, null, null);
    }

    @Override
    public OutboundResult pushInventory(String credentialsJson, List<InventoryUpdate> updates) {
        requireAuth(credentialsJson);
        return new OutboundResult(true, false, null, null);
    }

    @Override
    public OutboundResult pushFulfillment(String credentialsJson, FulfillmentUpdate update) {
        requireAuth(credentialsJson);
        return new OutboundResult(true, false, null, null);
    }

    @Override
    public OutboundResult pushShipment(String credentialsJson, ShipmentUpdate update) {
        requireAuth(credentialsJson);
        return new OutboundResult(true, false, null, null);
    }

    @Override
    public boolean validateWebhook(String credentialsJson, String rawBody, String signatureHeader) {
        // Foundation: accept only when signature header equals the configured mock secret marker.
        return signatureHeader != null
                && credentialsJson != null
                && credentialsJson.contains("webhookSecret")
                && signatureHeader.equals("mock-signature");
    }

    public InboundEventEnvelope toEventEnvelope(
            UUID channelConnectionId, MarketplaceDtos.MockInboundEventRequest request) {
        return new InboundEventEnvelope(
                channelConnectionId,
                ChannelType.MOCK.name(),
                request.eventType(),
                request.externalEventId(),
                request.externalResourceId(),
                request.sanitizedPayload() == null ? "{}" : request.sanitizedPayload(),
                request.receivedAt() == null ? Instant.now() : request.receivedAt());
    }

    private void requireAuth(String credentialsJson) {
        AuthResult result = authenticate(credentialsJson);
        if (!result.success()) {
            throw new ApiException(401, result.errorMessage() == null ? "MOCK auth failed" : result.errorMessage());
        }
    }

    private NormalizedOrder toNormalized(MarketplaceDtos.MockSeedOrderRequest request) {
        List<NormalizedOrderItem> items = request.items().stream()
                .map(item -> new NormalizedOrderItem(
                        item.externalSkuId(),
                        item.externalWarehouseId(),
                        item.quantity(),
                        item.unitPrice() == null ? BigDecimal.TEN : item.unitPrice(),
                        item.discount() == null ? BigDecimal.ZERO : item.discount(),
                        item.tax() == null ? BigDecimal.ZERO : item.tax()))
                .toList();
        MarketplaceDtos.MockAddress address = request.shippingAddress();
        return new NormalizedOrder(
                request.externalOrderId().trim(),
                request.orderDate() == null ? Instant.now() : request.orderDate(),
                request.customerName(),
                request.customerEmail(),
                request.customerPhone(),
                new NormalizedAddress(
                        address.line1(),
                        address.line2(),
                        address.city(),
                        address.state(),
                        address.postalCode(),
                        address.country()),
                request.currency() == null ? "INR" : request.currency(),
                request.discountAmount(),
                request.taxAmount(),
                request.shippingAmount(),
                request.notes(),
                items);
    }
}
