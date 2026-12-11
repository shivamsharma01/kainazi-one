package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceAuthType;
import com.kainazi.one.marketplace.MarketplaceCapability;
import com.kainazi.one.marketplace.MarketplaceInboundEventService;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapter;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.AuthResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.FulfillmentUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InboundEventEnvelope;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InventoryUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.OutboundResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.ShipmentUpdate;
import com.kainazi.one.marketplace.myntra.MyntraDtos.InventoryItem;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Myntra PPMP V4 adapter behind the shared {@link MarketplaceAdapter} interface.
 *
 * <p>What the generic interface can express is implemented for real: authenticate, refresh, pushInventory and raw
 * webhook capture. Everything else Myntra offers (accept/reject, RTD, RTS, documents, cancellation, simulator...)
 * needs data the generic interface cannot carry and is exposed through {@code /api/marketplace/myntra/**}.
 *
 * <p>Order fetch/import is deliberately <b>not</b> supported: Myntra pushes orders via callbacks whose schema is
 * missing from the workbook, and the order-detail response schema is blank, so no mapping can be verified.
 */
@Component
public class MyntraMarketplaceAdapter implements MarketplaceAdapter {

    public static final String INTEGRATION_VERSION = "myntra-ppmp-v4";
    public static final String RAW_CALLBACK_EVENT_TYPE = "MYNTRA_CALLBACK" + MarketplaceInboundEventService.RAW_EVENT_SUFFIX;

    private final MyntraClient client;
    private final MyntraProperties properties;
    private final ObjectMapper mapper;

    public MyntraMarketplaceAdapter(MyntraClient client, MyntraProperties properties, ObjectMapper mapper) {
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    public ChannelType marketplaceCode() {
        return ChannelType.MYNTRA;
    }

    @Override
    public String integrationVersion() {
        return INTEGRATION_VERSION;
    }

    @Override
    public MarketplaceAuthType authenticationType() {
        return MarketplaceAuthType.OAUTH2;
    }

    @Override
    public Set<MarketplaceCapability> capabilities() {
        return EnumSet.of(
                MarketplaceCapability.AUTHENTICATE,
                MarketplaceCapability.REFRESH_CREDENTIALS,
                MarketplaceCapability.PUSH_INVENTORY,
                MarketplaceCapability.WEBHOOK_EVENTS);
    }

    @Override
    public AuthResult authenticate(String credentialsJson) {
        return tokenCall(credentialsJson, false);
    }

    @Override
    public AuthResult refreshCredentials(String credentialsJson) {
        return tokenCall(credentialsJson, true);
    }

    private AuthResult tokenCall(String credentialsJson, boolean refresh) {
        try {
            MyntraCredentials credentials = MyntraCredentials.parse(mapper, credentialsJson);
            credentials.resolveBaseUri(properties);
            MyntraTokenManager.TokenResult result =
                    refresh ? client.refresh(credentials) : client.authenticate(credentials);
            return new AuthResult(result.success(), result.expiresAt(), result.errorCode(), result.errorMessage());
        } catch (MyntraException ex) {
            return new AuthResult(false, null, ex.getCode(), ex.getMessage());
        }
    }

    @Override
    public List<NormalizedOrder> fetchOrders(String credentialsJson) {
        throw blocked("Myntra delivers orders through callbacks; there is no verified order-list API");
    }

    @Override
    public NormalizedOrder fetchOrderDetail(String credentialsJson, String externalOrderId) {
        throw blocked("The GET order response schema is blank in the workbook, so it cannot be mapped to an internal order");
    }

    private static MyntraException blocked(String reason) {
        return new MyntraException(501, MyntraException.MAPPING_BLOCKED, reason);
    }

    @Override
    public OutboundResult pushInventory(String credentialsJson, List<InventoryUpdate> updates) {
        try {
            MyntraCredentials credentials = MyntraCredentials.parse(mapper, credentialsJson);
            int sla = credentials.effectiveProcessingSla(properties.getDefaultProcessingSla());
            List<InventoryItem> items = updates.stream()
                    .map(update -> new InventoryItem(
                            update.externalSkuId(),
                            update.externalWarehouseId(),
                            Math.max(0, update.availableQuantity()),
                            sla))
                    .toList();
            client.updateInventory(credentials, items, false);
            return new OutboundResult(true, false, null, null);
        } catch (MyntraException ex) {
            return new OutboundResult(false, ex.isRetryable(), ex.getCode(), ex.getMessage());
        }
    }

    @Override
    public OutboundResult pushFulfillment(String credentialsJson, FulfillmentUpdate update) {
        return unsupportedGeneric("Fulfillment");
    }

    @Override
    public OutboundResult pushShipment(String credentialsJson, ShipmentUpdate update) {
        return unsupportedGeneric("Shipment");
    }

    private static OutboundResult unsupportedGeneric(String what) {
        return new OutboundResult(
                false,
                false,
                MyntraException.CAPABILITY_UNAVAILABLE,
                what + " push needs warehouse/order-line/invoice data; use /api/marketplace/myntra/connections/{id}/orders/...");
    }

    @Override
    public boolean validateWebhook(String credentialsJson, String rawBody, String signatureHeader) {
        try {
            return MyntraCallbackAuth.isAuthorized(MyntraCredentials.parse(mapper, credentialsJson), signatureHeader);
        } catch (MyntraException ex) {
            return false;
        }
    }

    /** Raw capture only: no event type/id/resource can be derived without a verified callback schema. */
    @Override
    public InboundEventEnvelope parseWebhook(String rawBody) {
        return new InboundEventEnvelope(null, "MYNTRA", RAW_CALLBACK_EVENT_TYPE, null, null, rawBody, Instant.now());
    }
}
