package com.kainazi.one.marketplace.myntra;

import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.MAPPER;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.factory;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.mockify;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.mockifyWithToken;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.production;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kainazi.one.marketplace.myntra.MyntraDtos.Endpoint;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchLine;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.TaxEntry;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class MyntraRequestFactoryTest {

    // Loopback host so request-building unit tests exercise URL join without depending on external DNS.
    private static final String BASE = "http://127.0.0.1:9";
    private static final Endpoint ENDPOINT =
            new Endpoint("http://127.0.0.1:9/hook", Map.of("x-api-key", "cb-key"), "POST");

    private final MyntraRequestFactory factory = factory();

    private static List<String> names(JsonNode node) {
        return new java.util.ArrayList<>(node.propertyNames());
    }

    private JsonNode body(MyntraRequest request) {
        return MAPPER.readTree(request.body());
    }

    @Test
    void generateTokenUsesSecretKeyHeaderAndMerchantBody() {
        MyntraRequest request = factory.generateToken(mockify(BASE));

        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.uri().toString()).isEqualTo(BASE + "/authorization/generate_token");
        assertThat(request.header("secret_key")).isEqualTo("test-secret");
        assertThat(request.header("Content-Type")).isEqualTo("application/json");
        assertThat(request.hasHeader("access_token")).isFalse();
        assertThat(body(request).get("merchant_id").asString()).isEqualTo("TEST-MERCHANT");
    }

    @Test
    void refreshTokenUsesRefreshHeaderAndRequiresStoredRefreshToken() {
        MyntraRequest request = factory.refreshToken(mockifyWithToken(BASE));

        assertThat(request.uri().getPath()).isEqualTo("/authorization/refresh_token");
        assertThat(request.header("refresh_token")).isEqualTo("test-refresh");
        assertThat(request.hasHeader("secret_key")).isFalse();
        assertThat(body(request).get("merchant_id").asString()).isEqualTo("TEST-MERCHANT");

        assertThatThrownBy(() -> factory.refreshToken(mockify(BASE)))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining(MyntraException.AUTH_FAILED);
    }

    @Test
    void inventoryUpdateMatchesWorkbookStructureAndHeaders() {
        List<MyntraDtos.InventoryItem> items = List.of(
                new MyntraDtos.InventoryItem("SKU1", "WH1", 100, 3), new MyntraDtos.InventoryItem("SKU2", "WH2", 0, null));

        MyntraRequest sync = factory.inventoryUpdate(mockifyWithToken(BASE), "tok-1", items, false);
        MyntraRequest async = factory.inventoryUpdate(mockifyWithToken(BASE), "tok-1", items, true);

        assertThat(sync.method()).isEqualTo("PUT");
        assertThat(sync.uri().getPath()).isEqualTo("/partner/v4/inventory/update");
        assertThat(async.uri().getPath()).isEqualTo("/partner/v4/inventory/async/update");
        assertThat(sync.header("access_token")).isEqualTo("tok-1");
        assertThat(sync.header("x-partner-store")).isEqualTo("Myntra");
        assertThat(sync.header("Content-Type")).isEqualTo("application/json");
        // Inventory calls do not carry the mocking header in the workbook.
        assertThat(sync.hasHeader("mocking-partner-name")).isFalse();

        JsonNode rows = body(sync);
        assertThat(rows.isArray()).isTrue();
        assertThat(names(rows.get(0))).containsExactly("quantity", "sku", "processingSla", "store_code");
        assertThat(rows.get(0).get("quantity").asInt()).isEqualTo(100);
        assertThat(rows.get(0).get("sku").asString()).isEqualTo("SKU1");
        assertThat(rows.get(0).get("processingSla").asInt()).isEqualTo(3);
        assertThat(rows.get(0).get("store_code").asString()).isEqualTo("WH1");
        // Falls back to the configured default processing SLA (3) when neither item nor connection set one.
        assertThat(rows.get(1).get("processingSla").asInt()).isEqualTo(3);
    }

    @Test
    void inventoryUpdateUsesConnectionProcessingSlaDefault() {
        MyntraCredentials credentials = new MyntraCredentials(
                MyntraTestFixtures.CONNECTION, MyntraTestFixtures.TENANT, "M", "s-key", MyntraEnvironment.MOCKIFY, BASE,
                null, null, false, null, null, null, null, null, null, InventoryAvailableMode.ON_HAND, 7);

        MyntraRequest request = factory.inventoryUpdate(
                credentials, "tok", List.of(new MyntraDtos.InventoryItem("S", "W", 1, null)), false);

        assertThat(body(request).get(0).get("processingSla").asInt()).isEqualTo(7);
        // partnerStore defaults to Myntra
        assertThat(request.header("x-partner-store")).isEqualTo("Myntra");
    }

    @Test
    void inventoryBatchLargerThanTenIsRejectedAtRequestConstruction() {
        List<MyntraDtos.InventoryItem> eleven = new java.util.ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add(new MyntraDtos.InventoryItem("S" + i, "WH1", 1, 1));
        }
        assertThatThrownBy(() -> factory.inventoryUpdate(mockifyWithToken(BASE), "tok", eleven, false))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("10 SKUs");
    }

    @Test
    void mockingPartnerHeaderOnlyForMockifyAndOnlyWhereWorkbookShowsIt() {
        MyntraRequest rts = factory.readyToShip(mockifyWithToken(BASE), "tok", "TN123");
        assertThat(rts.method()).isEqualTo("PUT");
        assertThat(rts.uri().getPath()).isEqualTo("/partner/v4/trackingNumber/TN123/readyToShip");
        assertThat(rts.header("mocking-partner-name")).isEqualTo("test-partner");
        assertThat(rts.body()).isNull();

        for (MyntraRequest request : List.of(
                factory.getOrder(mockifyWithToken(BASE), "tok", "SO1"),
                factory.getPacket(mockifyWithToken(BASE), "tok", "P1"),
                factory.getInvoiceDetails(mockifyWithToken(BASE), "tok", "P1"),
                factory.getInvoiceDocument(mockifyWithToken(BASE), "tok", "P1"),
                factory.getShippingLabel(mockifyWithToken(BASE), "tok", "P1"),
                factory.generateToken(mockify(BASE)))) {
            assertThat(request.header("mocking-partner-name")).as(request.toString()).isEqualTo("test-partner");
        }

        // PRODUCTION: never, even if a partner name is stored.
        String prod = "https://example.com";
        MyntraCredentials production = production(null, prod, false);
        assertThat(production.mockingPartnerName()).isEqualTo("test-partner");
        for (MyntraRequest request : List.of(
                factory.readyToShip(production, "tok", "TN123"),
                factory.getOrder(production, "tok", "SO1"),
                factory.getPacket(production, "tok", "P1"),
                factory.getInvoiceDocument(production, "tok", "P1"),
                factory.getShippingLabel(production, "tok", "P1"),
                factory.generateToken(production))) {
            assertThat(request.hasHeader("mocking-partner-name")).as(request.toString()).isFalse();
            assertThat(request.uri().toString()).startsWith(prod);
        }

        // MOCKIFY without a configured name: no header.
        MyntraCredentials noName = new MyntraCredentials(
                MyntraTestFixtures.CONNECTION, MyntraTestFixtures.TENANT, "M", "s", MyntraEnvironment.MOCKIFY, BASE, null,
                null, false, null, null, null, null, null, null, InventoryAvailableMode.ON_HAND, null);
        assertThat(factory.getOrder(noName, "tok", "SO1").hasHeader("mocking-partner-name")).isFalse();
    }

    @Test
    void downloadsCarryNoContentTypeAndInvoiceUsesTypeQuery() {
        MyntraRequest invoice = factory.getInvoiceDocument(mockifyWithToken(BASE), "tok", "P1");
        assertThat(invoice.uri().toString()).isEqualTo(BASE + "/partner/v4/packet/P1/getDocument?type=invoice");
        assertThat(invoice.hasHeader("Content-Type")).isFalse();
        assertThat(invoice.header("access_token")).isEqualTo("tok");

        MyntraRequest label = factory.getShippingLabel(mockifyWithToken(BASE), "tok", "P1");
        assertThat(label.uri().getPath()).isEqualTo("/partner/v4/packet/P1/shippingLabel");
    }

    @Test
    void createMockOrderHasPpmpHeaderAndWorkbookBody() {
        MyntraDtos.MockOrderRequest request = new MyntraDtos.MockOrderRequest(
                ENDPOINT, 10, List.of("SKU1", "SKU2"), "WH1", null, null);

        MyntraRequest built = factory.createMockOrder(mockifyWithToken(BASE), "tok", request);

        assertThat(built.method()).isEqualTo("POST");
        assertThat(built.uri().getPath()).isEqualTo("/storefront/v4/mock/order");
        assertThat(built.header("ppmp")).isEqualTo("true");
        assertThat(built.header("access_token")).isEqualTo("tok");
        JsonNode json = body(built);
        assertThat(json.get("endpoint").get("url").asString()).isEqualTo(ENDPOINT.url());
        assertThat(json.get("endpoint").get("headers").get("x-api-key").asString()).isEqualTo("cb-key");
        assertThat(json.get("endpoint").get("method").asString()).isEqualTo("POST");
        assertThat(json.get("processingTime").asInt()).isEqualTo(10);
        assertThat(json.get("skus")).hasSize(2);
        assertThat(json.get("warehouse").asString()).isEqualTo("WH1");
    }

    @Test
    void ppmpHeaderIsOnlyOnMockOrderCreation() {
        MyntraRequest shipped = factory.simulatePacketEvent(mockifyWithToken(BASE), "tok", "P1", "shipped", ENDPOINT);
        assertThat(shipped.hasHeader("ppmp")).isFalse();
        assertThat(factory.acceptOrder(
                        mockifyWithToken(BASE), "tok", "SO1", new MyntraDtos.AcceptOrderRequest(null, "WH1", List.of("L1")))
                .hasHeader("ppmp"))
                .isFalse();
    }

    @Test
    void packetLifecycleSimulatorsAlwaysSendEmptyOrderLineIds() {
        for (String event : List.of("shipped", "delivered", "lost")) {
            MyntraRequest request = factory.simulatePacketEvent(mockifyWithToken(BASE), "tok", "P 1", event, ENDPOINT);

            assertThat(request.method()).isEqualTo("PUT");
            assertThat(request.uri().getRawPath()).isEqualTo("/storefront/v4/mock/packet/P%201/" + event);
            JsonNode json = body(request);
            assertThat(json.get("orderLineIds").isArray()).isTrue();
            assertThat(json.get("orderLineIds")).isEmpty();
            assertThat(json.get("endpoint").get("url").asString()).isEqualTo(ENDPOINT.url());
        }
        assertThatThrownBy(() -> factory.simulatePacketEvent(mockifyWithToken(BASE), "tok", "P1", "teleported", ENDPOINT))
                .isInstanceOf(MyntraException.class);
    }

    @Test
    void itemCancellationRequiresLinesWhileOnHoldDefaultsToEmpty() {
        MyntraRequest cancel = factory.simulateItemCancellation(
                mockifyWithToken(BASE), "tok", "SO1", ENDPOINT, List.of("L1", "L2"));
        assertThat(cancel.uri().getPath()).isEqualTo("/storefront/v4/mock/order/SO1/itemCancellation");
        assertThat(body(cancel).get("orderLineIds")).hasSize(2);
        assertThatThrownBy(() -> factory.simulateItemCancellation(mockifyWithToken(BASE), "tok", "SO1", ENDPOINT, List.of()))
                .isInstanceOf(MyntraException.class);

        MyntraRequest hold = factory.simulateOnHold(mockifyWithToken(BASE), "tok", "SO1", ENDPOINT, null);
        assertThat(hold.uri().getPath()).isEqualTo("/storefront/v4/mock/order/SO1/onhold");
        assertThat(body(hold).get("orderLineIds")).isEmpty();
    }

    @Test
    void flatAndReturnSimulatorsMatchWorkbookPathsAndBodies() {
        MyntraDtos.SimulatorFlatRequest flat = new MyntraDtos.SimulatorFlatRequest("", Map.of(), "", null);

        MyntraRequest unhold = factory.simulateUnhold(mockifyWithToken(BASE), "tok", "SO1", flat);
        assertThat(unhold.method()).isEqualTo("PUT");
        assertThat(unhold.uri().getPath()).isEqualTo("/storefront/v4/mock/order/SO1/unhold");
        assertThat(names(body(unhold))).containsExactly("url", "headers", "method");

        assertThat(factory.simulateRtoCreate(mockifyWithToken(BASE), "tok", "P1", flat).uri().getPath())
                .isEqualTo("/storefront/v4/mock/return/cou_P1");
        assertThat(factory.simulateRtoCreate(mockifyWithToken(BASE), "tok", "P1", flat).method()).isEqualTo("POST");
        assertThat(factory.simulateRtoUpdate(mockifyWithToken(BASE), "tok", "P1", flat).uri().getPath())
                .isEqualTo("/storefront/v4/mock/return/cou_P1/update");
        assertThat(factory.simulateRtvUpdate(mockifyWithToken(BASE), "tok", "R9", flat).uri().getPath())
                .isEqualTo("/storefront/v4/mock/return/cus_R9/update");

        MyntraRequest rtv = factory.simulateRtvCreate(
                mockifyWithToken(BASE), "tok", new MyntraDtos.ReturnSimulatorRequest(ENDPOINT, "SO1", "L1", null));
        assertThat(rtv.method()).isEqualTo("POST");
        assertThat(rtv.uri().getPath()).isEqualTo("/storefront/v4/mock/return/");
        assertThat(body(rtv).get("sellerOrderId").asString()).isEqualTo("SO1");
        assertThat(body(rtv).get("orderLineId").asString()).isEqualTo("L1");
        assertThat(body(rtv).has("endpoint")).isTrue();
    }

    @Test
    void simulatorRequestsCannotBeBuiltForProduction() {
        MyntraCredentials production = production(null, "https://example.com", false);
        List<Runnable> builders = List.of(
                () -> factory.createMockOrder(
                        production, "tok", new MyntraDtos.MockOrderRequest(ENDPOINT, null, List.of("S"), "W", null, null)),
                () -> factory.simulatePacketEvent(production, "tok", "P1", "shipped", ENDPOINT),
                () -> factory.simulateItemCancellation(production, "tok", "SO1", ENDPOINT, List.of("L1")),
                () -> factory.simulateOnHold(production, "tok", "SO1", ENDPOINT, List.of()),
                () -> factory.simulateUnhold(production, "tok", "SO1", null),
                () -> factory.simulateRtoCreate(production, "tok", "P1", null),
                () -> factory.simulateRtoUpdate(production, "tok", "P1", null),
                () -> factory.simulateRtvUpdate(production, "tok", "R1", null),
                () -> factory.simulateRtvCreate(
                        production, "tok", new MyntraDtos.ReturnSimulatorRequest(ENDPOINT, "SO1", "L1", null)));
        for (Runnable builder : builders) {
            assertThatThrownBy(builder::run)
                    .isInstanceOf(MyntraException.class)
                    .hasMessageContaining(MyntraException.SIMULATOR_NOT_ALLOWED_IN_PRODUCTION);
        }
    }

    @Test
    void readyToDispatchMyntraInvoiceVariantHasNoInvoiceFields() {
        ReadyToDispatchRequest request = new ReadyToDispatchRequest(
                "WH1", List.of(new ReadyToDispatchLine("SO1", "L1", null, null, null, null)));

        MyntraRequest built = factory.readyToDispatch(mockifyWithToken(BASE), "tok", request);

        assertThat(built.method()).isEqualTo("PUT");
        assertThat(built.uri().getPath()).isEqualTo("/partner/v4/order/readyToDispatch");
        JsonNode json = body(built);
        assertThat(json.get("warehouse").asString()).isEqualTo("WH1");
        JsonNode line = json.get("orderLineEntries").get(0);
        assertThat(names(line)).containsExactly("sellerOrderId", "orderLineId");
    }

    @Test
    void readyToDispatchSellerInvoiceVariantCarriesInvoiceAndTaxEntries() {
        ReadyToDispatchRequest request = new ReadyToDispatchRequest(
                "WH1",
                List.of(new ReadyToDispatchLine(
                        "SO1",
                        "L1",
                        "INV-1",
                        "10-01-2017 10:20:10",
                        new BigDecimal("1055.0"),
                        List.of(
                                new TaxEntry(new BigDecimal("5.5"), "CGST", new BigDecimal("55.0"), new BigDecimal("1000.0")),
                                new TaxEntry(new BigDecimal("5.5"), "SGST", new BigDecimal("55.0"), new BigDecimal("1000.0"))))));

        JsonNode line = body(factory.readyToDispatch(mockifyWithToken(BASE), "tok", request))
                .get("orderLineEntries")
                .get(0);

        assertThat(names(line)).containsExactly(
                "sellerOrderId", "orderLineId", "invoiceNumber", "invoiceDate", "unitTotalAmount", "taxEntries");
        assertThat(line.get("invoiceNumber").asString()).isEqualTo("INV-1");
        assertThat(line.get("invoiceDate").asString()).isEqualTo("10-01-2017 10:20:10");
        assertThat(line.get("unitTotalAmount").decimalValue()).isEqualByComparingTo("1055.0");
        assertThat(line.get("taxEntries")).hasSize(2);
        assertThat(names(line.get("taxEntries").get(0))).containsExactly("taxRate", "taxType", "unitTaxAmount", "unitTaxableAmount");
        assertThat(line.get("taxEntries").get(1).get("taxType").asString()).isEqualTo("SGST");
    }

    @Test
    void readyToDispatchRejectsMixedOrIncompleteVariants() {
        ReadyToDispatchLine myntra = new ReadyToDispatchLine("SO1", "L1", null, null, null, null);
        ReadyToDispatchLine seller = new ReadyToDispatchLine(
                "SO1", "L2", "INV-1", "10-01-2017 10:20:10", BigDecimal.TEN,
                List.of(new TaxEntry(BigDecimal.ONE, "CGST", BigDecimal.ONE, BigDecimal.TEN)));
        ReadyToDispatchLine incomplete = new ReadyToDispatchLine("SO1", "L3", "INV-2", null, null, null);

        assertThatThrownBy(() -> factory.readyToDispatch(
                        mockifyWithToken(BASE), "tok", new ReadyToDispatchRequest("WH1", List.of(myntra, seller))))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("variant");
        assertThatThrownBy(() -> factory.readyToDispatch(
                        mockifyWithToken(BASE), "tok", new ReadyToDispatchRequest("WH1", List.of(incomplete))))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("invoiceNumber");
    }

    @Test
    void acceptAndRejectBodiesFollowWorkbook() {
        MyntraRequest accept = factory.acceptOrder(
                mockifyWithToken(BASE), "tok", "SO 1", new MyntraDtos.AcceptOrderRequest(null, "WH1", List.of("L1", "L2")));
        assertThat(accept.uri().getRawPath()).isEqualTo("/partner/v4/order/SO%201/accept");
        JsonNode acceptBody = body(accept);
        // 06:30 UTC == 12:00 in the default Asia/Kolkata zone with the fixed test clock
        assertThat(acceptBody.get("eventTime").asString()).isEqualTo("2026-01-12 12:00:00");
        assertThat(acceptBody.get("warehouse").asString()).isEqualTo("WH1");
        assertThat(acceptBody.get("orderLineEntries")).hasSize(2);
        assertThat(acceptBody.get("orderLineEntries").get(0).get("orderLineId").asString()).isEqualTo("L1");

        MyntraRequest reject = factory.rejectOrder(
                mockifyWithToken(BASE),
                "tok",
                "SO1",
                new MyntraDtos.RejectOrderRequest(
                        "2022-02-09 17:30:00",
                        "WH1",
                        List.of(new MyntraDtos.RejectLine("L1", 3, Map.of("image_1", "https://img.example/1.png")))));
        JsonNode line = body(reject).get("orderLineEntries").get(0);
        assertThat(body(reject).get("eventTime").asString()).isEqualTo("2022-02-09 17:30:00");
        assertThat(line.get("rejectionReasonId").asInt()).isEqualTo(3);
        assertThat(line.get("imgUrl").get("image_1").asString()).isEqualTo("https://img.example/1.png");
    }

    @Test
    void cancelItemsAndCatalogBodiesFollowWorkbook() {
        MyntraRequest cancel = factory.cancelItems(
                mockifyWithToken(BASE), "tok", "SO1",
                new MyntraDtos.CancelItemsRequest(List.of(new MyntraDtos.CancelLine("L1", "out of stock"))));
        assertThat(cancel.uri().getPath()).isEqualTo("/partner/v4/order/SO1/cancelItems");
        assertThat(body(cancel).get(0).get("orderLineId").asString()).isEqualTo("L1");
        assertThat(body(cancel).get(0).get("comment").asString()).isEqualTo("out of stock");

        MyntraRequest sku = factory.upsertSkus(
                mockifyWithToken(BASE), "tok",
                new MyntraDtos.SkuPriceRequest(List.of(new MyntraDtos.SkuPrice("S1", new BigDecimal("499.00"))), null));
        assertThat(sku.method()).isEqualTo("PUT");
        assertThat(sku.uri().getPath()).isEqualTo("/sku");
        assertThat(body(sku).get(0).get("price").decimalValue()).isEqualByComparingTo("499.00");

        MyntraRequest warehouse = factory.upsertWarehouses(
                mockifyWithToken(BASE), "tok",
                new MyntraDtos.WarehouseSkusRequest(List.of(new MyntraDtos.WarehouseSkus("WH1", List.of("S1", "S2"))), null));
        assertThat(warehouse.uri().getPath()).isEqualTo("/warehouse");
        assertThat(body(warehouse).get(0).get("warehouseName").asString()).isEqualTo("WH1");
        assertThat(body(warehouse).get(0).get("skus")).hasSize(2);
    }

    @Test
    void searchFailureAckDiscountAndExpiryBodies() {
        MyntraRequest search = factory.inventorySearch(mockifyWithToken(BASE), "tok", List.of("SKU2", "SKU3"));
        assertThat(search.method()).isEqualTo("POST");
        assertThat(search.uri().getPath()).isEqualTo("/partner/v4/inventory/search");
        assertThat(body(search).isArray()).isTrue();
        assertThat(body(search).get(1).asString()).isEqualTo("SKU3");

        MyntraRequest ack = factory.failureInventory(mockifyWithToken(BASE), "tok", ENDPOINT);
        assertThat(ack.uri().getPath()).isEqualTo("/failureinventory/update");
        assertThat(names(body(ack))).containsExactly("url", "headers", "method");

        MyntraRequest discount = factory.discountOverride(
                mockifyWithToken(BASE), "tok",
                new MyntraDtos.DiscountOverrideRequest(
                        "09-02-2022 09:20:56", "01-06-2022 15:20:56", "FlatPercent",
                        List.of(new MyntraDtos.DiscountEntry("S1", BigDecimal.valueOf(20))), null));
        assertThat(discount.uri().getPath()).isEqualTo("/partner/v4/discount/override");
        assertThat(body(discount).get("discountType").asString()).isEqualTo("FlatPercent");
        assertThat(body(discount).get("discountEntries").get(0).get("sku").asString()).isEqualTo("S1");

        MyntraRequest expiry = factory.expiryUpdate(
                mockifyWithToken(BASE), "tok",
                new MyntraDtos.ExpiryUpdateRequest(List.of(new MyntraDtos.ExpiryEntry("S1", "2022-10-23")), null));
        assertThat(expiry.uri().getPath()).isEqualTo("/partner/v4/expiry/update");
        assertThat(body(expiry).get(0).get("expiryDate").asString()).isEqualTo("2022-10-23");
    }

    @Test
    void pathSegmentsAreEncodedAndTraversalRejected() {
        assertThat(factory.getOrder(mockifyWithToken(BASE), "tok", "A?B#C").uri().getRawPath())
                .isEqualTo("/partner/v4/order/A%3FB%23C");
        assertThatThrownBy(() -> factory.getOrder(mockifyWithToken(BASE), "tok", "../admin"))
                .isInstanceOf(MyntraException.class);
        assertThatThrownBy(() -> factory.getPacket(mockifyWithToken(BASE), "tok", "a/b"))
                .isInstanceOf(MyntraException.class);
        assertThatThrownBy(() -> factory.getPacket(mockifyWithToken(BASE), "tok", " "))
                .isInstanceOf(MyntraException.class);
    }

    @Test
    void requestToStringNeverExposesHeaders() {
        MyntraRequest request = factory.getOrder(mockifyWithToken(BASE), "very-secret-token", "SO1");

        assertThat(request.toString()).doesNotContain("very-secret-token").doesNotContain("access_token");
    }

    @Test
    void authorizedRequestsRequireAToken() {
        assertThatThrownBy(() -> factory.getOrder(mockify(BASE), null, "SO1"))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining(MyntraException.AUTH_FAILED);
    }

    @Test
    void baseUrlWithPathPrefixAndTrailingSlashIsJoinedCleanly() {
        MyntraRequest request = factory.getOrder(mockifyWithToken(BASE + "/gateway/"), "tok", "SO1");

        assertThat(request.uri().toString()).isEqualTo(BASE + "/gateway/partner/v4/order/SO1");
    }

    @Test
    void mockifyBaseUrlIsUsedForSimulatorWhilePartnerCallsStayOnBaseUrl() {
        MyntraCredentials credentials = new MyntraCredentials(
                MyntraTestFixtures.CONNECTION, MyntraTestFixtures.TENANT, "M", "s", MyntraEnvironment.MOCKIFY, BASE,
                "http://127.0.0.1:9443", null, false, null, null, "tok", null, null, null,
                InventoryAvailableMode.ON_HAND, null);

        assertThat(factory.getOrder(credentials, "tok", "SO1").uri().toString()).startsWith(BASE + "/");
        assertThat(factory.simulatePacketEvent(credentials, "tok", "P1", "shipped", ENDPOINT).uri().toString())
                .startsWith("http://127.0.0.1:9443/storefront/v4/mock/packet/P1/shipped");
    }
}
