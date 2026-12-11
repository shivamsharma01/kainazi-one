package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.marketplace.myntra.MyntraDtos.AcceptOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CancelItemsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.DiscountOverrideRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.Endpoint;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ExpiryUpdateRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.InventoryItem;
import com.kainazi.one.marketplace.myntra.MyntraDtos.MockOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.RejectOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReturnSimulatorRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SimulatorFlatRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SkuPriceRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.WarehouseSkusRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Typed entry point for every workbook API. Resolves a valid token, sends, and on a single 401 refreshes the token
 * and retries once. Returns raw responses; callers decide success/failure with {@link #requireSuccess}.
 *
 * <p>Simulator methods fail with SIMULATOR_NOT_ALLOWED_IN_PRODUCTION for PRODUCTION connections before any token
 * or network activity. Assignment Update (workbook row 27, "Not available currently") has no method here on purpose.
 */
@Component
public class MyntraClient {

    private final MyntraRequestFactory factory;
    private final MyntraHttpTransport transport;
    private final MyntraTokenManager tokens;
    private final MyntraProperties properties;

    public MyntraClient(
            MyntraRequestFactory factory,
            MyntraHttpTransport transport,
            MyntraTokenManager tokens,
            MyntraProperties properties) {
        this.factory = factory;
        this.transport = transport;
        this.tokens = tokens;
        this.properties = properties;
    }

    // ---- authorization -----------------------------------------------------------------------------------------

    public MyntraTokenManager.TokenResult authenticate(MyntraCredentials c) {
        return tokens.generate(c);
    }

    public MyntraTokenManager.TokenResult refresh(MyntraCredentials c) {
        return tokens.refresh(c);
    }

    // ---- inventory / catalog -----------------------------------------------------------------------------------

    /** Splits into batches of at most the configured size (<=10 SKUs) and stops at the first failing batch. */
    public List<MyntraResponse> updateInventory(MyntraCredentials c, List<InventoryItem> items, boolean async) {
        List<MyntraResponse> responses = new ArrayList<>();
        List<List<InventoryItem>> batches = partition(items, properties.effectiveInventoryBatchSize());
        for (int i = 0; i < batches.size(); i++) {
            List<InventoryItem> batch = batches.get(i);
            MyntraResponse response = execute(c, token -> factory.inventoryUpdate(c, token, batch, async));
            responses.add(response);
            requireSuccess(
                    response,
                    (async ? "inventory/async/update" : "inventory/update") + " batch " + (i + 1) + "/" + batches.size(),
                    c);
        }
        return responses;
    }

    public MyntraResponse failureInventory(MyntraCredentials c, Endpoint endpoint) {
        return execute(c, token -> factory.failureInventory(c, token, endpoint));
    }

    public List<MyntraResponse> searchInventory(MyntraCredentials c, List<String> skus) {
        List<MyntraResponse> responses = new ArrayList<>();
        for (List<String> batch : partition(skus, properties.effectiveInventoryBatchSize())) {
            MyntraResponse response = execute(c, token -> factory.inventorySearch(c, token, batch));
            requireSuccess(response, "inventory/search", c);
            responses.add(response);
        }
        return responses;
    }

    public MyntraResponse discountOverride(MyntraCredentials c, DiscountOverrideRequest r) {
        return execute(c, token -> factory.discountOverride(c, token, r));
    }

    public MyntraResponse expiryUpdate(MyntraCredentials c, ExpiryUpdateRequest r) {
        return execute(c, token -> factory.expiryUpdate(c, token, r));
    }

    public MyntraResponse upsertSkus(MyntraCredentials c, SkuPriceRequest r) {
        return execute(c, token -> factory.upsertSkus(c, token, r));
    }

    public MyntraResponse upsertWarehouses(MyntraCredentials c, WarehouseSkusRequest r) {
        return execute(c, token -> factory.upsertWarehouses(c, token, r));
    }

    // ---- order lifecycle ---------------------------------------------------------------------------------------

    public MyntraResponse acceptOrder(MyntraCredentials c, String sellerOrderId, AcceptOrderRequest r) {
        return execute(c, token -> factory.acceptOrder(c, token, sellerOrderId, r));
    }

    public MyntraResponse rejectOrder(MyntraCredentials c, String sellerOrderId, RejectOrderRequest r) {
        return execute(c, token -> factory.rejectOrder(c, token, sellerOrderId, r));
    }

    public MyntraResponse readyToDispatch(MyntraCredentials c, ReadyToDispatchRequest r) {
        return execute(c, token -> factory.readyToDispatch(c, token, r));
    }

    public MyntraResponse readyToShip(MyntraCredentials c, String trackingNumber) {
        return execute(c, token -> factory.readyToShip(c, token, trackingNumber));
    }

    public MyntraResponse cancelItems(MyntraCredentials c, String sellerOrderId, CancelItemsRequest r) {
        return execute(c, token -> factory.cancelItems(c, token, sellerOrderId, r));
    }

    // ---- reads / documents -------------------------------------------------------------------------------------

    public MyntraResponse getOrder(MyntraCredentials c, String sellerOrderId) {
        return execute(c, token -> factory.getOrder(c, token, sellerOrderId));
    }

    public MyntraResponse getPacket(MyntraCredentials c, String packetId) {
        return execute(c, token -> factory.getPacket(c, token, packetId));
    }

    public MyntraResponse getInvoiceDetails(MyntraCredentials c, String packetId) {
        return execute(c, token -> factory.getInvoiceDetails(c, token, packetId));
    }

    public MyntraResponse downloadInvoice(MyntraCredentials c, String packetId) {
        return execute(c, token -> factory.getInvoiceDocument(c, token, packetId));
    }

    public MyntraResponse downloadShippingLabel(MyntraCredentials c, String packetId) {
        return execute(c, token -> factory.getShippingLabel(c, token, packetId));
    }

    // ---- Mockify simulator -------------------------------------------------------------------------------------

    public MyntraResponse createMockOrder(MyntraCredentials c, MockOrderRequest r) {
        guardSimulator(c);
        return execute(c, token -> factory.createMockOrder(c, token, r));
    }

    public MyntraResponse simulatePacketEvent(MyntraCredentials c, String packetId, String event, Endpoint endpoint) {
        guardSimulator(c);
        return execute(c, token -> factory.simulatePacketEvent(c, token, packetId, event, endpoint));
    }

    public MyntraResponse simulateItemCancellation(
            MyntraCredentials c, String sellerOrderId, Endpoint endpoint, List<String> lines) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateItemCancellation(c, token, sellerOrderId, endpoint, lines));
    }

    public MyntraResponse simulateOnHold(
            MyntraCredentials c, String sellerOrderId, Endpoint endpoint, List<String> lines) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateOnHold(c, token, sellerOrderId, endpoint, lines));
    }

    public MyntraResponse simulateUnhold(MyntraCredentials c, String sellerOrderId, SimulatorFlatRequest flat) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateUnhold(c, token, sellerOrderId, flat));
    }

    public MyntraResponse simulateRtoCreate(MyntraCredentials c, String packetId, SimulatorFlatRequest flat) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateRtoCreate(c, token, packetId, flat));
    }

    public MyntraResponse simulateRtoUpdate(MyntraCredentials c, String packetId, SimulatorFlatRequest flat) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateRtoUpdate(c, token, packetId, flat));
    }

    public MyntraResponse simulateRtvCreate(MyntraCredentials c, ReturnSimulatorRequest r) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateRtvCreate(c, token, r));
    }

    public MyntraResponse simulateRtvUpdate(MyntraCredentials c, String returnId, SimulatorFlatRequest flat) {
        guardSimulator(c);
        return execute(c, token -> factory.simulateRtvUpdate(c, token, returnId, flat));
    }

    // ---- plumbing ----------------------------------------------------------------------------------------------

    private void guardSimulator(MyntraCredentials c) {
        c.resolveSimulatorUri(properties); // throws SIMULATOR_NOT_ALLOWED_IN_PRODUCTION / config errors
    }

    /** Validates configuration (incl. PRODUCTION_CONFIGURATION_REQUIRED) before any token or network use. */
    private MyntraResponse execute(MyntraCredentials c, Function<String, MyntraRequest> build) {
        c.resolveBaseUri(properties);
        String rateKey = c.connectionId() != null ? c.connectionId().toString() : "merchant:" + c.merchantId();
        String token = tokens.accessToken(c);
        MyntraResponse response = transport.send(rateKey, build.apply(token));
        if (response.statusCode() == 401) {
            String fresh = tokens.refreshAfterUnauthorized(c, token);
            response = transport.send(rateKey, build.apply(fresh));
        }
        return response;
    }

    public void requireSuccess(MyntraResponse response, String operation, MyntraCredentials c) {
        if (!response.isSuccess()) {
            throw MyntraException.fromUpstream(
                    response.statusCode(), operation, MyntraRedactor.redact(response.snippet(200), c));
        }
    }

    static <T> List<List<T>> partition(List<T> items, int size) {
        List<List<T>> batches = new ArrayList<>();
        for (int i = 0; i < items.size(); i += size) {
            batches.add(List.copyOf(items.subList(i, Math.min(items.size(), i + size))));
        }
        return batches;
    }
}
