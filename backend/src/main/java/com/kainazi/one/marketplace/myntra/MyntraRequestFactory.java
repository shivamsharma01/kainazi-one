package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.marketplace.myntra.MyntraDtos.AcceptOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CancelItemsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.DiscountOverrideRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.Endpoint;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ExpiryUpdateRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.MockOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchLine;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.RejectOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReturnSimulatorRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SimulatorFlatRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SkuPriceRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.WarehouseSkusRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Builds every workbook request structure (method, path, headers, JSON body) without performing I/O.
 * Pure and deterministic so it can be unit tested exhaustively.
 *
 * <p>Header rules:
 * <ul>
 *   <li>{@code access_token} on every authorized call, {@code x-partner-store} from credentials
 *       (workbook mixes {@code Myntra}/{@code MYNTRA}; one configured value is used consistently).</li>
 *   <li>{@code mocking-partner-name} only for MOCKIFY connections with a configured name, and only on the calls
 *       where the workbook shows it (token generation, readyToShip, GET order/packet/invoice, documents).</li>
 *   <li>{@code ppmp: true} only on mock order creation.</li>
 * </ul>
 */
@Component
public class MyntraRequestFactory {

    static final DateTimeFormatter EVENT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ObjectMapper mapper;
    private final MyntraProperties properties;
    private final Clock clock;

    @Autowired
    public MyntraRequestFactory(ObjectMapper mapper, MyntraProperties properties) {
        this(mapper, properties, Clock.systemUTC());
    }

    public MyntraRequestFactory(ObjectMapper mapper, MyntraProperties properties, Clock clock) {
        this.mapper = mapper;
        this.properties = properties;
        this.clock = clock;
    }

    // ===== authorization ===========================================================================================

    /** POST /authorization/generate_token (headers secret_key, Content-Type; body {merchant_id}). */
    public MyntraRequest generateToken(MyntraCredentials c) {
        c.requireGenerationKey();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("secret_key", c.secretKey());
        headers.put("Content-Type", "application/json");
        mockingHeader(c, headers);
        return new MyntraRequest("POST", partner(c, "/authorization/generate_token"), headers, merchantBody(c));
    }

    /** POST /authorization/refresh_token (headers refresh_token, Content-Type; body {merchant_id}). */
    public MyntraRequest refreshToken(MyntraCredentials c) {
        c.requireAuthSecrets();
        if (c.refreshToken() == null || c.refreshToken().isBlank()) {
            throw new MyntraException(
                    409, MyntraException.AUTH_FAILED, "No refresh token is stored; generate a token first");
        }
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("refresh_token", c.refreshToken());
        headers.put("Content-Type", "application/json");
        return new MyntraRequest("POST", partner(c, "/authorization/refresh_token"), headers, merchantBody(c));
    }

    private String merchantBody(MyntraCredentials c) {
        ObjectNode body = mapper.createObjectNode();
        body.put("merchant_id", c.merchantId());
        return mapper.writeValueAsString(body);
    }

    // ===== inventory / catalog =====================================================================================

    /** PUT /partner/v4/inventory/update | /inventory/async/update, body [{quantity,sku,processingSla,store_code}]. */
    public MyntraRequest inventoryUpdate(
            MyntraCredentials c, String token, List<MyntraDtos.InventoryItem> items, boolean async) {
        if (items == null || items.isEmpty()) {
            throw MyntraException.invalid("At least one inventory item is required");
        }
        if (items.size() > MyntraProperties.MAX_INVENTORY_BATCH) {
            throw MyntraException.invalid(
                    "Inventory batch exceeds " + MyntraProperties.MAX_INVENTORY_BATCH + " SKUs per call");
        }
        ArrayNode body = mapper.createArrayNode();
        for (MyntraDtos.InventoryItem item : items) {
            if (item.quantity() == null || item.quantity() < 0) {
                throw MyntraException.invalid("Inventory quantity must be resolved and non-negative for SKU " + item.sku());
            }
            ObjectNode row = body.addObject();
            row.put("quantity", item.quantity());
            row.put("sku", item.sku());
            row.put("processingSla", item.processingSla() != null
                    ? item.processingSla()
                    : c.effectiveProcessingSla(properties.getDefaultProcessingSla()));
            row.put("store_code", item.storeCode());
        }
        String path = async ? "/partner/v4/inventory/async/update" : "/partner/v4/inventory/update";
        return partnerJson("PUT", c, token, path, mapper.writeValueAsString(body), false);
    }

    /** POST /failureinventory/update, body {url, headers, method}. */
    public MyntraRequest failureInventory(MyntraCredentials c, String token, Endpoint endpoint) {
        return partnerJson("POST", c, token, "/failureinventory/update", mapper.writeValueAsString(flat(endpoint)), false);
    }

    /** POST /partner/v4/inventory/search, body ["SKU", ...]. */
    public MyntraRequest inventorySearch(MyntraCredentials c, String token, List<String> skus) {
        if (skus == null || skus.isEmpty()) {
            throw MyntraException.invalid("At least one SKU is required");
        }
        ArrayNode body = mapper.createArrayNode();
        skus.forEach(body::add);
        return partnerJson("POST", c, token, "/partner/v4/inventory/search", mapper.writeValueAsString(body), false);
    }

    /** OPTIONAL: PUT /partner/v4/discount/override. */
    public MyntraRequest discountOverride(MyntraCredentials c, String token, DiscountOverrideRequest r) {
        ObjectNode body = mapper.createObjectNode();
        body.put("startDate", r.startDate());
        body.put("endDate", r.endDate());
        body.put("discountType", r.discountType());
        ArrayNode entries = body.putArray("discountEntries");
        r.discountEntries().forEach(entry -> {
            ObjectNode row = entries.addObject();
            row.put("sku", entry.sku());
            row.put("discount", entry.discount());
        });
        return partnerJson("PUT", c, token, "/partner/v4/discount/override", mapper.writeValueAsString(body), false);
    }

    /** OPTIONAL: PUT /partner/v4/expiry/update, body [{sku, expiryDate}]. */
    public MyntraRequest expiryUpdate(MyntraCredentials c, String token, ExpiryUpdateRequest r) {
        ArrayNode body = mapper.createArrayNode();
        r.entries().forEach(entry -> {
            ObjectNode row = body.addObject();
            row.put("sku", entry.sku());
            row.put("expiryDate", entry.expiryDate());
        });
        return partnerJson("PUT", c, token, "/partner/v4/expiry/update", mapper.writeValueAsString(body), false);
    }

    /** PUT /sku, body [{sku, price}]. */
    public MyntraRequest upsertSkus(MyntraCredentials c, String token, SkuPriceRequest r) {
        ArrayNode body = mapper.createArrayNode();
        r.items().forEach(item -> {
            ObjectNode row = body.addObject();
            row.put("sku", item.sku());
            row.put("price", item.price());
        });
        return partnerJson("PUT", c, token, "/sku", mapper.writeValueAsString(body), false);
    }

    /** PUT /warehouse, body [{warehouseName, skus[]}]. */
    public MyntraRequest upsertWarehouses(MyntraCredentials c, String token, WarehouseSkusRequest r) {
        ArrayNode body = mapper.createArrayNode();
        r.items().forEach(item -> {
            ObjectNode row = body.addObject();
            row.put("warehouseName", item.warehouseName());
            ArrayNode skus = row.putArray("skus");
            item.skus().forEach(skus::add);
        });
        return partnerJson("PUT", c, token, "/warehouse", mapper.writeValueAsString(body), false);
    }

    // ===== order lifecycle =========================================================================================

    /** PUT /partner/v4/order/{id}/accept. */
    public MyntraRequest acceptOrder(MyntraCredentials c, String token, String sellerOrderId, AcceptOrderRequest r) {
        ObjectNode body = mapper.createObjectNode();
        body.put("eventTime", eventTime(r.eventTime()));
        body.put("warehouse", r.warehouse());
        ArrayNode lines = body.putArray("orderLineEntries");
        r.orderLineIds().forEach(id -> lines.addObject().put("orderLineId", id));
        return partnerJson(
                "PUT", c, token, "/partner/v4/order/" + seg(sellerOrderId) + "/accept", mapper.writeValueAsString(body), false);
    }

    /** PUT /partner/v4/order/{id}/reject. */
    public MyntraRequest rejectOrder(MyntraCredentials c, String token, String sellerOrderId, RejectOrderRequest r) {
        ObjectNode body = mapper.createObjectNode();
        body.put("eventTime", eventTime(r.eventTime()));
        body.put("warehouse", r.warehouse());
        ArrayNode lines = body.putArray("orderLineEntries");
        r.orderLines().forEach(line -> {
            ObjectNode row = lines.addObject();
            row.put("orderLineId", line.orderLineId());
            row.put("rejectionReasonId", line.rejectionReasonId());
            if (line.imgUrl() != null && !line.imgUrl().isEmpty()) {
                ObjectNode images = row.putObject("imgUrl");
                line.imgUrl().forEach(images::put);
            }
        });
        return partnerJson(
                "PUT", c, token, "/partner/v4/order/" + seg(sellerOrderId) + "/reject", mapper.writeValueAsString(body), false);
    }

    /**
     * PUT /partner/v4/order/readyToDispatch. Two workbook variants, chosen from the lines:
     * Myntra generated invoice (no invoice fields) or seller generated invoice (invoiceNumber, invoiceDate,
     * unitTotalAmount, taxEntries). A request mixing both is rejected.
     */
    public MyntraRequest readyToDispatch(MyntraCredentials c, String token, ReadyToDispatchRequest r) {
        boolean seller = isSellerInvoice(r.orderLines().get(0));
        ObjectNode body = mapper.createObjectNode();
        body.put("warehouse", r.warehouse());
        ArrayNode lines = body.putArray("orderLineEntries");
        for (ReadyToDispatchLine line : r.orderLines()) {
            if (isSellerInvoice(line) != seller) {
                throw MyntraException.invalid(
                        "readyToDispatch lines must all use the Myntra invoice variant or all use the seller invoice variant");
            }
            ObjectNode row = lines.addObject();
            row.put("sellerOrderId", line.sellerOrderId());
            row.put("orderLineId", line.orderLineId());
            if (seller) {
                requireSellerInvoiceFields(line);
                row.put("invoiceNumber", line.invoiceNumber());
                row.put("invoiceDate", line.invoiceDate());
                row.put("unitTotalAmount", line.unitTotalAmount());
                ArrayNode taxes = row.putArray("taxEntries");
                line.taxEntries().forEach(tax -> {
                    ObjectNode taxRow = taxes.addObject();
                    taxRow.put("taxRate", tax.taxRate());
                    taxRow.put("taxType", tax.taxType());
                    taxRow.put("unitTaxAmount", tax.unitTaxAmount());
                    taxRow.put("unitTaxableAmount", tax.unitTaxableAmount());
                });
            }
        }
        return partnerJson("PUT", c, token, "/partner/v4/order/readyToDispatch", mapper.writeValueAsString(body), false);
    }

    private static boolean isSellerInvoice(ReadyToDispatchLine line) {
        return line.invoiceNumber() != null
                || line.invoiceDate() != null
                || line.unitTotalAmount() != null
                || (line.taxEntries() != null && !line.taxEntries().isEmpty());
    }

    private static void requireSellerInvoiceFields(ReadyToDispatchLine line) {
        if (line.invoiceNumber() == null
                || line.invoiceNumber().isBlank()
                || line.invoiceDate() == null
                || line.invoiceDate().isBlank()
                || line.unitTotalAmount() == null
                || line.taxEntries() == null
                || line.taxEntries().isEmpty()) {
            throw MyntraException.invalid(
                    "Seller invoice variant requires invoiceNumber, invoiceDate, unitTotalAmount and taxEntries on every line");
        }
    }

    /** PUT /partner/v4/trackingNumber/{tn}/readyToShip (no body). */
    public MyntraRequest readyToShip(MyntraCredentials c, String token, String trackingNumber) {
        return partnerJson(
                "PUT",
                c,
                token,
                "/partner/v4/trackingNumber/" + seg(trackingNumber) + "/readyToShip",
                null,
                true);
    }

    /** PUT /partner/v4/order/{id}/cancelItems, body [{orderLineId, comment}]. */
    public MyntraRequest cancelItems(MyntraCredentials c, String token, String sellerOrderId, CancelItemsRequest r) {
        ArrayNode body = mapper.createArrayNode();
        r.items().forEach(item -> {
            ObjectNode row = body.addObject();
            row.put("orderLineId", item.orderLineId());
            row.put("comment", item.comment() == null ? "" : item.comment());
        });
        return partnerJson(
                "PUT", c, token, "/partner/v4/order/" + seg(sellerOrderId) + "/cancelItems", mapper.writeValueAsString(body), false);
    }

    // ===== reads ===================================================================================================

    public MyntraRequest getOrder(MyntraCredentials c, String token, String sellerOrderId) {
        return partnerJson("GET", c, token, "/partner/v4/order/" + seg(sellerOrderId), null, true);
    }

    public MyntraRequest getPacket(MyntraCredentials c, String token, String packetId) {
        return partnerJson("GET", c, token, "/partner/v4/packet/" + seg(packetId), null, true);
    }

    public MyntraRequest getInvoiceDetails(MyntraCredentials c, String token, String packetId) {
        return partnerJson("GET", c, token, "/partner/v4/packet/" + seg(packetId) + "/getInvoiceDetails", null, true);
    }

    /** GET /partner/v4/packet/{id}/getDocument?type=invoice (workbook sends no Content-Type here). */
    public MyntraRequest getInvoiceDocument(MyntraCredentials c, String token, String packetId) {
        return download(c, token, "/partner/v4/packet/" + seg(packetId) + "/getDocument?type=invoice");
    }

    /** GET /partner/v4/packet/{id}/shippingLabel. */
    public MyntraRequest getShippingLabel(MyntraCredentials c, String token, String packetId) {
        return download(c, token, "/partner/v4/packet/" + seg(packetId) + "/shippingLabel");
    }

    private MyntraRequest download(MyntraCredentials c, String token, String path) {
        Map<String, String> headers = authorizedHeaders(c, token, false);
        mockingHeader(c, headers);
        return new MyntraRequest("GET", partner(c, path), headers, null);
    }

    // ===== Mockify simulator (never built for PRODUCTION) ==========================================================

    /** POST /storefront/v4/mock/order with header ppmp:true; body {endpoint, processingTime, skus[], warehouse}. */
    public MyntraRequest createMockOrder(MyntraCredentials c, String token, MockOrderRequest r) {
        ObjectNode body = mapper.createObjectNode();
        body.set("endpoint", endpointNode(r.endpoint()));
        if (r.processingTime() != null) {
            body.put("processingTime", r.processingTime());
        }
        ArrayNode skus = body.putArray("skus");
        r.skus().forEach(skus::add);
        body.put("warehouse", r.warehouse());
        URI uri = simulator(c, "/storefront/v4/mock/order");
        Map<String, String> headers = authorizedHeaders(c, token, true);
        headers.put("ppmp", "true");
        return new MyntraRequest("POST", uri, headers, mapper.writeValueAsString(body));
    }

    /** PUT /storefront/v4/mock/packet/{id}/(shipped|delivered|lost); orderLineIds ALWAYS []. */
    public MyntraRequest simulatePacketEvent(MyntraCredentials c, String token, String packetId, String event, Endpoint endpoint) {
        if (!List.of("shipped", "delivered", "lost").contains(event)) {
            throw MyntraException.invalid("Unsupported packet simulator event");
        }
        ObjectNode body = mapper.createObjectNode();
        body.set("endpoint", endpointNode(endpoint));
        body.putArray("orderLineIds");
        return simulatorJson("PUT", c, token, "/storefront/v4/mock/packet/" + seg(packetId) + "/" + event, body);
    }

    /** PUT /storefront/v4/mock/order/{id}/itemCancellation, body {endpoint, orderLineIds:[...]}. */
    public MyntraRequest simulateItemCancellation(
            MyntraCredentials c, String token, String sellerOrderId, Endpoint endpoint, List<String> orderLineIds) {
        if (orderLineIds == null || orderLineIds.isEmpty()) {
            throw MyntraException.invalid("itemCancellation requires at least one orderLineId");
        }
        return simulatorOrderLines(c, token, sellerOrderId, "itemCancellation", endpoint, orderLineIds);
    }

    /** PUT /storefront/v4/mock/order/{id}/onhold, body {endpoint, orderLineIds:[...]} (workbook sample is []). */
    public MyntraRequest simulateOnHold(
            MyntraCredentials c, String token, String sellerOrderId, Endpoint endpoint, List<String> orderLineIds) {
        return simulatorOrderLines(c, token, sellerOrderId, "onhold", endpoint, orderLineIds == null ? List.of() : orderLineIds);
    }

    private MyntraRequest simulatorOrderLines(
            MyntraCredentials c, String token, String sellerOrderId, String action, Endpoint endpoint, List<String> lines) {
        ObjectNode body = mapper.createObjectNode();
        body.set("endpoint", endpointNode(endpoint));
        ArrayNode ids = body.putArray("orderLineIds");
        lines.forEach(ids::add);
        return simulatorJson("PUT", c, token, "/storefront/v4/mock/order/" + seg(sellerOrderId) + "/" + action, body);
    }

    /**
     * PUT /storefront/v4/mock/order/{id}/unhold. Workbook body is the flat placeholder {url, headers, method}
     * (blank values); shape unverified, sent exactly as supplied.
     */
    public MyntraRequest simulateUnhold(MyntraCredentials c, String token, String sellerOrderId, SimulatorFlatRequest flat) {
        return simulatorJson("PUT", c, token, "/storefront/v4/mock/order/" + seg(sellerOrderId) + "/unhold", flatNode(flat));
    }

    /** POST /storefront/v4/mock/return/cou_{packetId} (RTO / courier return), flat placeholder body. */
    public MyntraRequest simulateRtoCreate(MyntraCredentials c, String token, String packetId, SimulatorFlatRequest flat) {
        return simulatorJson("POST", c, token, "/storefront/v4/mock/return/cou_" + seg(packetId), flatNode(flat));
    }

    /** PUT /storefront/v4/mock/return/cou_{packetId}/update, flat placeholder body. */
    public MyntraRequest simulateRtoUpdate(MyntraCredentials c, String token, String packetId, SimulatorFlatRequest flat) {
        return simulatorJson("PUT", c, token, "/storefront/v4/mock/return/cou_" + seg(packetId) + "/update", flatNode(flat));
    }

    /** POST /storefront/v4/mock/return/ (RTV / customer return), body {endpoint, sellerOrderId, orderLineId}. */
    public MyntraRequest simulateRtvCreate(MyntraCredentials c, String token, ReturnSimulatorRequest r) {
        ObjectNode body = mapper.createObjectNode();
        body.set("endpoint", endpointNode(r.endpoint()));
        body.put("sellerOrderId", r.sellerOrderId());
        body.put("orderLineId", r.orderLineId());
        return simulatorJson("POST", c, token, "/storefront/v4/mock/return/", body);
    }

    /** PUT /storefront/v4/mock/return/cus_{returnId}/update, flat placeholder body. */
    public MyntraRequest simulateRtvUpdate(MyntraCredentials c, String token, String returnId, SimulatorFlatRequest flat) {
        return simulatorJson("PUT", c, token, "/storefront/v4/mock/return/cus_" + seg(returnId) + "/update", flatNode(flat));
    }

    // ===== helpers =================================================================================================

    private MyntraRequest simulatorJson(String method, MyntraCredentials c, String token, String path, ObjectNode body) {
        URI uri = simulator(c, path);
        return new MyntraRequest(method, uri, authorizedHeaders(c, token, true), mapper.writeValueAsString(body));
    }

    private MyntraRequest partnerJson(
            String method, MyntraCredentials c, String token, String path, String body, boolean mocking) {
        Map<String, String> headers = authorizedHeaders(c, token, true);
        if (mocking) {
            mockingHeader(c, headers);
        }
        return new MyntraRequest(method, partner(c, path), headers, body);
    }

    private Map<String, String> authorizedHeaders(MyntraCredentials c, String token, boolean contentType) {
        if (token == null || token.isBlank()) {
            throw new MyntraException(409, MyntraException.AUTH_FAILED, "No access token available");
        }
        Map<String, String> headers = new LinkedHashMap<>();
        if (contentType) {
            headers.put("Content-Type", "application/json");
        }
        headers.put("x-partner-store", c.effectivePartnerStore());
        headers.put("access_token", token);
        return headers;
    }

    private void mockingHeader(MyntraCredentials c, Map<String, String> headers) {
        if (c.sendsMockingHeader()) {
            headers.put("mocking-partner-name", c.mockingPartnerName());
        }
    }

    private URI partner(MyntraCredentials c, String pathAndQuery) {
        return join(c.resolveBaseUri(properties), pathAndQuery);
    }

    private URI simulator(MyntraCredentials c, String pathAndQuery) {
        return join(c.resolveSimulatorUri(properties), pathAndQuery);
    }

    private static URI join(URI base, String pathAndQuery) {
        String root = base.toString();
        while (root.endsWith("/")) {
            root = root.substring(0, root.length() - 1);
        }
        return URI.create(root + pathAndQuery);
    }

    /** Percent-encodes a single path segment; rejects blanks and path traversal. */
    static String seg(String value) {
        if (value == null || value.isBlank() || value.contains("/") || value.contains("\\") || value.contains("..")) {
            throw MyntraException.invalid("A valid identifier is required in the request path");
        }
        return URLEncoder.encode(value.trim(), StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String eventTime(String given) {
        if (given != null && !given.isBlank()) {
            return given.trim();
        }
        return ZonedDateTime.now(clock).withZoneSameInstant(ZoneId.of(properties.getEventTimeZone())).format(EVENT_TIME);
    }

    private ObjectNode endpointNode(Endpoint endpoint) {
        ObjectNode node = mapper.createObjectNode();
        node.put("url", endpoint.url());
        ObjectNode headers = node.putObject("headers");
        if (endpoint.headers() != null) {
            endpoint.headers().forEach(headers::put);
        }
        node.put("method", endpoint.method());
        return node;
    }

    private ObjectNode flat(Endpoint endpoint) {
        ObjectNode node = mapper.createObjectNode();
        node.put("url", endpoint.url());
        ObjectNode headers = node.putObject("headers");
        if (endpoint.headers() != null) {
            endpoint.headers().forEach(headers::put);
        }
        node.put("method", endpoint.method());
        return node;
    }

    private ObjectNode flatNode(SimulatorFlatRequest flat) {
        ObjectNode node = mapper.createObjectNode();
        node.put("url", flat == null || flat.url() == null ? "" : flat.url());
        ObjectNode headers = node.putObject("headers");
        if (flat != null && flat.headers() != null) {
            flat.headers().forEach(headers::put);
        }
        node.put("method", flat == null || flat.method() == null ? "" : flat.method());
        return node;
    }
}
