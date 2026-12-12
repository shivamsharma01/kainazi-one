package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import com.kainazi.one.marketplace.MarketplaceDtos;
import com.kainazi.one.marketplace.MarketplaceMockProperties;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentMap;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@EnableConfigurationProperties(MarketplaceMockProperties.class)
public class MockMarketplaceAdapter implements MarketplaceAdapter {

    static final String CONTEXT_CONNECTION_ID = "connectionId";
    static final String CONTEXT_TENANT_ID = "tenantId";

    private final ConcurrentMap<String, NormalizedOrder> seededOrders = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<String> insertionOrder = new ConcurrentLinkedQueue<>();
    private final MarketplaceMockProperties properties;
    private final ObjectMapper mapper;

    public MockMarketplaceAdapter(MarketplaceMockProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
    }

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
        requireEnabled();
        if (credentialsJson == null || credentialsJson.isBlank() || !credentialsJson.contains("apiKey")) {
            return new AuthResult(false, null, "INVALID_CREDENTIALS", "MOCK credentials must include apiKey");
        }
        return new AuthResult(true, Instant.now().plusSeconds(3600), null, null);
    }

    public NormalizedOrder seedOrder(
            UUID tenantId, UUID connectionId, MarketplaceDtos.MockSeedOrderRequest request) {
        requireEnabled();
        if (tenantId == null || connectionId == null) {
            throw new ApiException(500, "MOCK seed requires tenant and connection context");
        }
        NormalizedOrder order = toNormalized(request);
        String key = storageKey(tenantId, connectionId, order.externalOrderId());
        seededOrders.put(key, order);
        insertionOrder.offer(key);
        evictIfNeeded();
        return order;
    }

    @Override
    public List<NormalizedOrder> fetchOrders(String credentialsJson) {
        requireAuth(credentialsJson);
        Scope scope = requireScope(credentialsJson);
        List<NormalizedOrder> out = new ArrayList<>();
        String prefix = scope.tenantId() + ":" + scope.connectionId() + ":";
        for (Map.Entry<String, NormalizedOrder> entry : seededOrders.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                out.add(entry.getValue());
            }
        }
        return out;
    }

    @Override
    public NormalizedOrder fetchOrderDetail(String credentialsJson, String externalOrderId) {
        requireAuth(credentialsJson);
        Scope scope = requireScope(credentialsJson);
        NormalizedOrder order = seededOrders.get(storageKey(scope.tenantId(), scope.connectionId(), externalOrderId));
        if (order == null) {
            throw new ApiException(404, "MOCK order not found: " + externalOrderId);
        }
        return order;
    }

    @Override
    public OutboundResult acknowledgeOrder(String credentialsJson, String externalOrderId) {
        requireAuth(credentialsJson);
        Scope scope = requireScope(credentialsJson);
        if (!seededOrders.containsKey(storageKey(scope.tenantId(), scope.connectionId(), externalOrderId))) {
            return new OutboundResult(false, false, "NOT_FOUND", "MOCK order not found");
        }
        return new OutboundResult(true, false, null, null);
    }

    @Override
    public OutboundResult pushInventory(String credentialsJson, List<InventoryUpdate> updates) {
        requireAuth(credentialsJson);
        if (credentialsJson != null && credentialsJson.contains("\"failInventory\":true")) {
            return new OutboundResult(false, true, "MOCK_FAIL", "Mock inventory push failed");
        }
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
        requireEnabled();
        return signatureHeader != null
                && credentialsJson != null
                && credentialsJson.contains("webhookSecret")
                && signatureHeader.equals("mock-signature");
    }

    public InboundEventEnvelope toEventEnvelope(
            UUID channelConnectionId, MarketplaceDtos.MockInboundEventRequest request) {
        requireEnabled();
        return new InboundEventEnvelope(
                channelConnectionId,
                ChannelType.MOCK.name(),
                request.eventType(),
                request.externalEventId(),
                request.externalResourceId(),
                request.sanitizedPayload() == null ? "{}" : request.sanitizedPayload(),
                request.receivedAt() == null ? Instant.now() : request.receivedAt());
    }

    /** Test/helper access: number of seeded entries currently retained. */
    int seededSize() {
        return seededOrders.size();
    }

    private void requireEnabled() {
        if (!properties.isEnabled()) {
            throw new ApiException(403, "MOCK marketplace operations are disabled in this environment");
        }
    }

    private void requireAuth(String credentialsJson) {
        requireEnabled();
        AuthResult result = authenticate(credentialsJson);
        if (!result.success()) {
            throw new ApiException(401, result.errorMessage() == null ? "MOCK auth failed" : result.errorMessage());
        }
    }

    private Scope requireScope(String credentialsJson) {
        try {
            JsonNode root = mapper.readTree(credentialsJson);
            UUID connectionId = uuid(text(root, CONTEXT_CONNECTION_ID));
            UUID tenantId = uuid(text(root, CONTEXT_TENANT_ID));
            if (connectionId == null || tenantId == null) {
                throw new ApiException(500, "MOCK credentials are missing connection context");
            }
            return new Scope(tenantId, connectionId);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(500, "MOCK credentials are missing connection context");
        }
    }

    private void evictIfNeeded() {
        int max = Math.max(1, properties.getMaxSeededOrders());
        while (seededOrders.size() > max) {
            String oldest = insertionOrder.poll();
            if (oldest == null) {
                // Queue drifted; drop an arbitrary entry.
                Iterator<String> keys = seededOrders.keySet().iterator();
                if (!keys.hasNext()) {
                    return;
                }
                oldest = keys.next();
            }
            seededOrders.remove(oldest);
        }
    }

    private static String storageKey(UUID tenantId, UUID connectionId, String externalOrderId) {
        return tenantId + ":" + connectionId + ":" + externalOrderId.trim();
    }

    private static String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asString();
        return value == null || value.isBlank() ? null : value;
    }

    private static UUID uuid(String text) {
        if (text == null) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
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

    private record Scope(UUID tenantId, UUID connectionId) {
    }
}
