package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.shipping.CredentialCipher;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** End-to-end Myntra integration against a JDK HttpServer standing in for Myntra/Mockify. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MyntraMarketplaceFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    private MyntraTestServer myntra;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CredentialCipher cipher;

    @AfterEach
    void stopFakeMyntra() {
        myntra.close();
    }

    @BeforeEach
    void startFakeMyntra() {
        myntra = new MyntraTestServer();
        myntra.on("POST /authorization/generate_token", request ->
                MyntraTestServer.Reply.json(
                        200, "{\"access_token\":\"acc-" + UUID.randomUUID() + "\",\"refresh_token\":\"ref-x\",\"expires_in\":3600}"));
        myntra.on("PUT /partner/v4/inventory/update", 200, "{}");
        myntra.on("PUT /partner/v4/inventory/async/update", 200, "{}");
        myntra.on("PUT /partner/v4/order/readyToDispatch", 200, "{}");
        myntra.on("PUT /partner/v4/order/SO-1/accept", 200, "{\"status\":\"ok\"}");
    }

    // ---------------------------------------------------------------------------------------------------

    @Test
    void partnerFlowEndToEndWithTokensInventoryOrdersDocumentsAndCallbacks() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Myn A " + suffix, "owner-myn-" + suffix + "@myn.test");
        Session other = register("Myn B " + suffix, "owner-myn-b-" + suffix + "@myn.test");
        String memberToken = addMember(seller.token(), "member-myn-" + suffix + "@myn.test");

        // contract + adapter registry
        mockMvc.perform(get("/api/marketplace/myntra/contract")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/marketplace/myntra/contract").header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.number==27)].classification").value("NOT_AVAILABLE"))
                .andExpect(jsonPath("$[?(@.number==9)].classification").value("MOCKIFY_ONLY"));
        mockMvc.perform(get("/api/marketplace/adapters").header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.marketplaceCode=='MYNTRA')].integrationVersion").value("myntra-ppmp-v4"))
                .andExpect(jsonPath("$[?(@.marketplaceCode=='MYNTRA')].capabilities[*]", hasItem("PUSH_INVENTORY")))
                .andExpect(jsonPath("$[?(@.marketplaceCode=='MYNTRA')].capabilities[*]", not(hasItem("FETCH_ORDER_DETAIL"))));

        // connection + credentials (owner only, masked, encrypted at rest)
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra " + suffix, "MYN-" + suffix);
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mockifyCredentials("test-secret-" + suffix, "cb-key-" + suffix)))
                .andExpect(status().isForbidden());
        MvcResult stored = mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mockifyCredentials("test-secret-" + suffix, "cb-key-" + suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialsConfigured").value(true))
                .andExpect(jsonPath("$.integrationVersion").value("myntra-ppmp-v4"))
                .andReturn();
        assertThat(stored.getResponse().getContentAsString()).doesNotContain("test-secret");

        mockMvc.perform(get(path(connectionId, "/credentials")).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchantId").value("TEST-MERCHANT"))
                .andExpect(jsonPath("$.secretKeyConfigured").value(true))
                .andExpect(jsonPath("$.secretKey").doesNotExist())
                .andExpect(jsonPath("$.callbackApiKey").doesNotExist())
                .andExpect(jsonPath("$.callbackApiKeyConfigured").value(true))
                .andExpect(jsonPath("$.accessTokenPresent").value(false))
                .andExpect(content().string(not(containsString("test-secret"))));
        mockMvc.perform(get(path(connectionId, "/credentials")).header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        String ciphertext = ciphertext(connectionId);
        assertThat(ciphertext).isNotBlank().doesNotContain("test-secret").doesNotContain("TEST-MERCHANT");
        assertThat(cipher.decrypt(ciphertext)).contains("test-secret-" + suffix);

        // token generation persists the (encrypted) token and marks the connection healthy
        mockMvc.perform(post(path(connectionId, "/token/generate")).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authStatus").value("HEALTHY"))
                .andExpect(jsonPath("$.tokenExpiresAt").exists());
        var tokenCall = myntra.requestsTo("POST", "/authorization/generate_token").get(0);
        assertThat(tokenCall.header("secret_key")).isEqualTo("test-secret-" + suffix);
        assertThat(tokenCall.header("mocking-partner-name")).isEqualTo("test-partner");
        assertThat(JsonPath.<String>read(tokenCall.body(), "$.merchant_id")).isEqualTo("TEST-MERCHANT");
        String decrypted = cipher.decrypt(ciphertext(connectionId));
        assertThat(JsonPath.<String>read(decrypted, "$.accessToken")).startsWith("acc-");
        assertThat(JsonPath.<String>read(decrypted, "$.refreshToken")).isEqualTo("ref-x");
        assertThat(JsonPath.<String>read(decrypted, "$.secretKey")).isEqualTo("test-secret-" + suffix);
        assertThat(ciphertext(connectionId)).doesNotContain("acc-");
        mockMvc.perform(get(path(connectionId, "/credentials")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.accessTokenPresent").value(true))
                .andExpect(jsonPath("$.refreshTokenPresent").value(true))
                .andExpect(content().string(not(containsString("acc-"))));

        // inventory: 12 explicit SKUs -> two batches (10 + 2) via the sync service
        StringBuilder items = new StringBuilder();
        for (int i = 1; i <= 12; i++) {
            items.append(i > 1 ? "," : "")
                    .append("{\"sku\":\"SKU").append(i).append("\",\"storeCode\":\"WH1\",\"quantity\":").append(i).append("}");
        }
        MvcResult inventory = mockMvc.perform(post(path(connectionId, "/inventory/update"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + items + "],\"idempotencyKey\":\"inv-" + suffix + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.body", hasSize(2)))
                .andReturn();
        String inventorySyncId = JsonPath.read(inventory.getResponse().getContentAsString(), "$.syncOperationId");
        var batches = myntra.requestsTo("PUT", "/partner/v4/inventory/update");
        assertThat(batches).hasSize(2);
        assertThat(JsonPath.<java.util.List<?>>read(batches.get(0).body(), "$")).hasSize(10);
        assertThat(JsonPath.<java.util.List<?>>read(batches.get(1).body(), "$")).hasSize(2);
        assertThat(batches.get(0).header("access_token")).startsWith("acc-");
        assertThat(batches.get(0).header("x-partner-store")).isEqualTo("Myntra");
        assertThat(JsonPath.<Integer>read(batches.get(0).body(), "$[0].processingSla")).isEqualTo(3);

        // same idempotency key: replayed, Myntra not called again
        mockMvc.perform(post(path(connectionId, "/inventory/update"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + items + "],\"idempotencyKey\":\"inv-" + suffix + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncOperationId").value(inventorySyncId))
                .andExpect(jsonPath("$.notes[0]", containsString("Idempotent replay")));
        assertThat(myntra.requestsTo("PUT", "/partner/v4/inventory/update")).hasSize(2);
        mockMvc.perform(get("/api/marketplace/sync-operations/" + inventorySyncId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.operationType").value("INVENTORY_SYNC"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        // inventory derived from internal stock through channel mappings (on hand 20, reserved 5)
        String product = createProduct(seller.token(), "Myntra Tee " + suffix);
        String sku = createSku(seller.token(), product, "MYN-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "Delhi", "MYN-WH-" + suffix);
        createMapping("/api/skus/" + sku + "/mappings", seller, connectionId, "externalSkuId", "EXT-SKU");
        createMapping("/api/warehouses/" + warehouse + "/mappings", seller, connectionId, "externalWarehouseId", "EXT-WH");
        receiveStock(seller.token(), sku, warehouse, 20);
        String internalOrder = createOrder(seller.token(), connectionId, sku, warehouse, 5);
        mockMvc.perform(post("/api/orders/" + internalOrder + "/confirm")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        myntra.reset();
        mockMvc.perform(post(path(connectionId, "/inventory/update"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"sku\":\"EXT-SKU\",\"storeCode\":\"EXT-WH\"}]}"))
                .andExpect(status().isOk());
        assertThat(JsonPath.<Integer>read(myntra.requestsTo("PUT", "/partner/v4/inventory/update").get(0).body(), "$[0].quantity"))
                .isEqualTo(15);
        // switching the mode keeps the stored partner key (omitted) and resets tokens; quantity becomes on-hand
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":\"TEST-MERCHANT\",\"inventoryAvailableMode\":\"ON_HAND\"}"))
                .andExpect(status().isOk());
        myntra.reset();
        mockMvc.perform(post(path(connectionId, "/inventory/update"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"sku\":\"EXT-SKU\",\"storeCode\":\"EXT-WH\"}]}"))
                .andExpect(status().isOk());
        assertThat(JsonPath.<Integer>read(myntra.requestsTo("PUT", "/partner/v4/inventory/update").get(0).body(), "$[0].quantity"))
                .isEqualTo(20);
        assertThat(myntra.requestsTo("POST", "/authorization/generate_token")).hasSize(1); // re-generated on demand
        assertThat(myntra.requestsTo("POST", "/authorization/generate_token").get(0).header("secret_key"))
                .isEqualTo("test-secret-" + suffix);

        // unmapped SKU: clear 422, nothing sent
        myntra.reset();
        mockMvc.perform(post(path(connectionId, "/inventory/update"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"sku\":\"UNMAPPED\",\"storeCode\":\"EXT-WH\"}]}"))
                .andExpect(status().isUnprocessableEntity());
        assertThat(myntra.requestsTo("PUT", "/partner/v4/inventory/update")).isEmpty();

        // Mockify mock order: ppmp header, body, sellerOrderId extraction and explicit link to an internal order
        myntra.on("POST /storefront/v4/mock/order", 200, "{\"sellerOrderId\":\"SO-1\",\"partnerResponse\":{\"status\":200}}");
        mockMvc.perform(post(path(connectionId, "/simulator/orders"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "endpoint":{"url":"http://callback.example.test/hook","headers":{"x-api-key":"abcd"},"method":"POST"},
                                  "processingTime":10,"skus":["SKU1","SKU2"],"warehouse":"WH1","internalOrderId":"%s"
                                }
                                """.formatted(internalOrder)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.body.sellerOrderId").value("SO-1"))
                .andExpect(jsonPath("$.notes[*]", hasItem("sellerOrderId=SO-1")));
        var mockOrder = myntra.requestsTo("POST", "/storefront/v4/mock/order").get(0);
        assertThat(mockOrder.header("ppmp")).isEqualTo("true");
        assertThat(JsonPath.<String>read(mockOrder.body(), "$.warehouse")).isEqualTo("WH1");
        assertThat(JsonPath.<java.util.List<?>>read(mockOrder.body(), "$.skus")).hasSize(2);
        mockMvc.perform(get(path(connectionId, "/links")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].sellerOrderId").value("SO-1"))
                .andExpect(jsonPath("$[0].orderId").value(internalOrder));
        mockMvc.perform(post(path(connectionId, "/orders/SO-OTHER/link"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"%s\"}".formatted(internalOrder)))
                .andExpect(status().isConflict());
        mockMvc.perform(post(path(connectionId, "/orders/SO-X/link"))
                        .header("Authorization", bearer(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":\"%s\"}".formatted(internalOrder)))
                .andExpect(status().isNotFound());

        // accept: idempotent by body
        String acceptBody = "{\"eventTime\":\"2026-01-12 12:00:00\",\"warehouse\":\"WH1\",\"orderLineIds\":[\"L1\"]}";
        myntra.reset();
        mockMvc.perform(put(path(connectionId, "/orders/SO-1/accept"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncStatus").value("SUCCEEDED"));
        mockMvc.perform(put(path(connectionId, "/orders/SO-1/accept"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(acceptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes[0]", containsString("Idempotent replay")));
        assertThat(myntra.requestsTo("PUT", "/partner/v4/order/SO-1/accept")).hasSize(1);
        assertThat(JsonPath.<String>read(myntra.requestsTo("PUT", "/partner/v4/order/SO-1/accept").get(0).body(),
                        "$.orderLineEntries[0].orderLineId"))
                .isEqualTo("L1");

        // ready to dispatch: Myntra-invoice and seller-invoice variants
        mockMvc.perform(put(path(connectionId, "/orders/ready-to-dispatch"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouse\":\"WH1\",\"orderLines\":[{\"sellerOrderId\":\"SO-1\",\"orderLineId\":\"L1\"}]}"))
                .andExpect(status().isOk());
        mockMvc.perform(put(path(connectionId, "/orders/ready-to-dispatch"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"warehouse":"WH1","orderLines":[{
                                  "sellerOrderId":"SO-1","orderLineId":"L2","invoiceNumber":"INV-9","invoiceDate":"10-01-2017 10:20:10",
                                  "unitTotalAmount":1055.0,
                                  "taxEntries":[{"taxRate":5.5,"taxType":"CGST","unitTaxAmount":55.0,"unitTaxableAmount":1000.0},
                                                {"taxRate":5.5,"taxType":"SGST","unitTaxAmount":55.0,"unitTaxableAmount":1000.0}]
                                }]}
                                """))
                .andExpect(status().isOk());
        var rtd = myntra.requestsTo("PUT", "/partner/v4/order/readyToDispatch");
        assertThat(rtd).hasSize(2);
        assertThat(JsonPath.<java.util.Map<String, Object>>read(rtd.get(0).body(), "$.orderLineEntries[0]"))
                .containsOnlyKeys("sellerOrderId", "orderLineId");
        assertThat(JsonPath.<String>read(rtd.get(1).body(), "$.orderLineEntries[0].invoiceNumber")).isEqualTo("INV-9");
        assertThat(JsonPath.<java.util.List<?>>read(rtd.get(1).body(), "$.orderLineEntries[0].taxEntries")).hasSize(2);
        // mixed variants are rejected before any call
        mockMvc.perform(put(path(connectionId, "/orders/ready-to-dispatch"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"warehouse":"WH1","orderLines":[
                                  {"sellerOrderId":"SO-1","orderLineId":"L1"},
                                  {"sellerOrderId":"SO-1","orderLineId":"L2","invoiceNumber":"INV-9"}]}
                                """))
                .andExpect(status().isBadRequest());
        assertThat(myntra.requestsTo("PUT", "/partner/v4/order/readyToDispatch")).hasSize(2);
        // F-36: RTD is HTTP-only; it must not change the linked internal order.
        mockMvc.perform(get("/api/orders/" + internalOrder).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // packet read -> packet ref; ready to ship carries the mocking header; documents are stored
        myntra.on("GET /partner/v4/packet/P-1", 200, "{\"packetId\":\"P-1\",\"customer\":{\"name\":\"Do Not Store\"}}");
        mockMvc.perform(get(path(connectionId, "/packets/P-1")).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body.packetId").value("P-1"));
        assertThat(myntra.requestsTo("GET", "/partner/v4/packet/P-1").get(0).header("mocking-partner-name"))
                .isEqualTo("test-partner");
        mockMvc.perform(get(path(connectionId, "/packets")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("FETCHED"))
                .andExpect(jsonPath("$[0].rawSummary", containsString("topLevelFields")))
                .andExpect(jsonPath("$[0].rawSummary", not(containsString("Do Not Store"))));
        mockMvc.perform(post(path(connectionId, "/packets"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packetId\":\"P-1\",\"trackingNumber\":\"TN-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trackingNumber").value("TN-1"));
        myntra.on("PUT /partner/v4/trackingNumber/TN-1/readyToShip", 200, "{}");
        mockMvc.perform(put(path(connectionId, "/tracking-numbers/TN-1/ready-to-ship")).header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
        assertThat(myntra.requestsTo("PUT", "/partner/v4/trackingNumber/TN-1/readyToShip").get(0).header("mocking-partner-name"))
                .isEqualTo("test-partner");
        mockMvc.perform(get(path(connectionId, "/packets")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$[0].status").value("READY_TO_SHIP"));
        // F-54: a later GET packet must not regress READY_TO_SHIP to FETCHED.
        mockMvc.perform(get(path(connectionId, "/packets/P-1")).header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
        mockMvc.perform(get(path(connectionId, "/packets")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$[0].status").value("READY_TO_SHIP"));

        // F-54: accept identity ignores eventTime; different warehouse is a different operation.
        myntra.reset();
        myntra.on("PUT /partner/v4/order/SO-1/accept", 200, "{\"status\":\"ok\"}");
        mockMvc.perform(put(path(connectionId, "/orders/SO-1/accept"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventTime\":\"2026-02-01 09:00:00\",\"warehouse\":\"WH1\",\"orderLineIds\":[\"L1\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes[0]", containsString("Idempotent replay")));
        assertThat(myntra.requestsTo("PUT", "/partner/v4/order/SO-1/accept")).isEmpty();
        mockMvc.perform(put(path(connectionId, "/orders/SO-1/accept"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventTime\":\"2026-02-01 09:00:00\",\"warehouse\":\"WH2\",\"orderLineIds\":[\"L1\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncStatus").value("SUCCEEDED"));
        assertThat(myntra.requestsTo("PUT", "/partner/v4/order/SO-1/accept")).hasSize(1);

        byte[] pdf = "%PDF-1.4 test invoice".getBytes(StandardCharsets.UTF_8);
        myntra.on("GET /partner/v4/packet/P-1/getDocument", request -> MyntraTestServer.Reply.bytes(200, "application/pdf", pdf));
        MvcResult fetched = mockMvc.perform(post(path(connectionId, "/packets/P-1/documents/invoice"))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.document.docType").value("INVOICE"))
                .andExpect(jsonPath("$.document.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.document.byteSize").value(pdf.length))
                .andExpect(jsonPath("$.call.body").doesNotExist())
                .andReturn();
        assertThat(myntra.requestsTo("GET", "/partner/v4/packet/P-1/getDocument").get(0).query()).isEqualTo("type=invoice");
        String documentId = JsonPath.read(fetched.getResponse().getContentAsString(), "$.document.id");
        assertThat(mockMvc.perform(get("/api/marketplace/myntra/documents/" + documentId + "/content")
                                .header("Authorization", bearer(seller)))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PDF))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray())
                .isEqualTo(pdf);
        mockMvc.perform(get("/api/marketplace/myntra/documents/" + documentId + "/content")
                        .header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path(connectionId, "/packets/P-1/documents")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$", hasSize(1)));

        // F-36: successful cancelItems is not mapped onto internal lines/reservations.
        myntra.on("PUT /partner/v4/order/SO-1/cancelItems", 200, "{\"status\":\"ok\"}");
        mockMvc.perform(put(path(connectionId, "/orders/SO-1/cancel-items"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"orderLineId\":\"L1\",\"comment\":\"oos\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncStatus").value("SUCCEEDED"));
        mockMvc.perform(get("/api/orders/" + internalOrder).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // failed upstream call is audited (FAILED sync row survives) and mapped to 422
        myntra.on("PUT /partner/v4/order/SO-1/cancelItems", 400, "{\"message\":\"line already shipped\"}");
        mockMvc.perform(put(path(connectionId, "/orders/SO-1/cancel-items"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"orderLineId\":\"L2\",\"comment\":\"oos\"}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error", containsString("MYNTRA_REQUEST_REJECTED")));
        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items[?(@.operationType=='ORDER_CANCELLATION')].status",
                        hasItem("FAILED")));
        mockMvc.perform(get("/api/orders/" + internalOrder).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // Assignment Update is exposed as unavailable and never reaches Myntra
        myntra.reset();
        mockMvc.perform(put(path(connectionId, "/simulator/orders/SO-1/assignment-update"))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.error", containsString("MYNTRA_CAPABILITY_UNAVAILABLE")));
        assertThat(myntra.requests()).isEmpty();

        // packet simulator: orderLineIds always []
        myntra.on("PUT /storefront/v4/mock/packet/P-1/shipped", 200, "{}");
        mockMvc.perform(put(path(connectionId, "/simulator/packets/P-1/shipped"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":{\"url\":\"http://cb.example.test\",\"headers\":{},\"method\":\"POST\"}}"))
                .andExpect(status().isOk());
        assertThat(JsonPath.<java.util.List<?>>read(
                        myntra.requestsTo("PUT", "/storefront/v4/mock/packet/P-1/shipped").get(0).body(), "$.orderLineIds"))
                .isEmpty();

        // callbacks: x-api-key auth, raw capture only, tenant resolved from the connection
        String callbackPath = "/api/marketplace/myntra/callbacks/" + connectionId;
        String rawCallback = "{\"anything\":\"unverified schema\",\"orderId\":\"SO-NEW\",\"n\":1}";
        mockMvc.perform(post(callbackPath).contentType(MediaType.APPLICATION_JSON).content(rawCallback))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(callbackPath).header("x-api-key", "wrong").contentType(MediaType.APPLICATION_JSON).content(rawCallback))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + UUID.randomUUID())
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rawCallback))
                .andExpect(status().isUnauthorized());
        MvcResult callback = mockMvc.perform(post(callbackPath)
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rawCallback))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andReturn();
        String eventId = JsonPath.read(callback.getResponse().getContentAsString(), "$.eventId");
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].eventType").value("MYNTRA_CALLBACK_RAW"))
                .andExpect(jsonPath("$.items[0].processingStatus").value("IGNORED"))
                .andExpect(jsonPath("$.items[0].replayEligible").value(false))
                .andExpect(jsonPath("$.items[0].processingError", containsString("verified callback schema")));
        mockMvc.perform(get("/api/marketplace/myntra/callbacks/" + eventId + "/raw").header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(content().string(rawCallback));
        mockMvc.perform(get("/api/marketplace/myntra/callbacks/" + eventId + "/raw").header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(other)))
                .andExpect(jsonPath("$.items", hasSize(0)));
        mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay").header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());
        // no order was auto-created from the assumed payload
        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(0)));

        // tenant isolation on every operation family
        String sku1 = "{\"items\":[{\"sku\":\"S\",\"storeCode\":\"W\",\"quantity\":1}]}";
        String mockBody = "{\"endpoint\":{\"url\":\"http://x\",\"method\":\"POST\"},\"skus\":[\"S\"],\"warehouse\":\"W\"}";
        mockMvc.perform(get(path(connectionId, "/credentials")).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(path(connectionId, "/token/generate")).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(path(connectionId, "/inventory/update"))
                        .header("Authorization", bearer(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sku1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path(connectionId, "/orders/SO-1")).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path(connectionId, "/links")).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(path(connectionId, "/packets")).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(path(connectionId, "/simulator/orders"))
                        .header("Authorization", bearer(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mockBody))
                .andExpect(status().isNotFound());
        assertThat(myntra.requests()).hasSize(1); // only the earlier shipped simulator call; other-tenant calls sent nothing
    }

    // ---------------------------------------------------------------------------------------------------

    @Test
    void productionConfigurationIsValidatedBeforeCredentialsAreStored() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Myn Prod " + suffix, "owner-prod-" + suffix + "@myn.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra Prod " + suffix, "PROD-" + suffix);

        String[] unsafe = {
            // PRODUCTION without a production URL
            "{\"merchantId\":\"M\",\"secretKey\":\"test-secret\",\"environment\":\"PRODUCTION\"}",
            // PRODUCTION pointing at the staging HTTP host, even when claiming it is configured
            "{\"merchantId\":\"M\",\"secretKey\":\"test-secret\",\"environment\":\"PRODUCTION\","
                    + "\"baseUrl\":\"http://pretrtest-neo.myntapi.com\",\"productionBaseUrlConfigured\":true}",
            // PRODUCTION over plain HTTP
            "{\"merchantId\":\"M\",\"secretKey\":\"test-secret\",\"environment\":\"PRODUCTION\","
                    + "\"productionBaseUrl\":\"http://example.com\"}",
            // PRODUCTION pointing at the Mockify host
            "{\"merchantId\":\"M\",\"secretKey\":\"test-secret\",\"environment\":\"PRODUCTION\","
                    + "\"productionBaseUrl\":\"https://mockify.myntrainfo.com\"}"
        };
        for (String body : unsafe) {
            mockMvc.perform(put(path(connectionId, "/credentials"))
                            .header("Authorization", bearer(seller))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error", containsString("PRODUCTION_CONFIGURATION_REQUIRED")));
        }
        mockMvc.perform(get("/api/channels/" + connectionId).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialsConfigured").value(false));

        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"M","secretKey":"test-secret","environment":"PRODUCTION",
                                 "productionBaseUrl":"https://example.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialsConfigured").value(true));
        mockMvc.perform(get(path(connectionId, "/credentials")).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.environment").value("PRODUCTION"))
                .andExpect(jsonPath("$.productionBaseUrl").value("https://example.com"));
        assertThat(myntra.requests()).isEmpty();
    }

    @Test
    void productionSimulatorEndpointsAreRefusedBeforeAnyNetworkCall() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Myn Prod2 " + suffix, "owner-prod2-" + suffix + "@myn.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra Prod2 " + suffix, "PROD2-" + suffix);
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"merchantId":"M","secretKey":"test-secret","environment":"PRODUCTION",
                                 "productionBaseUrl":"https://example.com","mockingPartnerName":"must-not-be-sent"}
                                """))
                .andExpect(status().isOk());
        myntra.reset();

        String endpoint = "{\"url\":\"http://cb.example.test\",\"headers\":{},\"method\":\"POST\"}";
        mockMvc.perform(post(path(connectionId, "/simulator/orders"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":" + endpoint + ",\"skus\":[\"S\"],\"warehouse\":\"W\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", containsString("SIMULATOR_NOT_ALLOWED_IN_PRODUCTION")));
        for (String action : new String[] {"shipped", "delivered", "lost"}) {
            mockMvc.perform(put(path(connectionId, "/simulator/packets/P1/" + action))
                            .header("Authorization", bearer(seller))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"endpoint\":" + endpoint + "}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(put(path(connectionId, "/simulator/orders/SO1/item-cancellation"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":" + endpoint + ",\"orderLineIds\":[\"L1\"]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path(connectionId, "/simulator/orders/SO1/onhold"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":" + endpoint + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path(connectionId, "/simulator/orders/SO1/unhold")).header("Authorization", bearer(seller)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path(connectionId, "/simulator/returns/rto/P1")).header("Authorization", bearer(seller)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path(connectionId, "/simulator/returns/rto/P1/update")).header("Authorization", bearer(seller)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path(connectionId, "/simulator/returns/rtv/R1/update")).header("Authorization", bearer(seller)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path(connectionId, "/simulator/returns/rtv"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":" + endpoint + ",\"sellerOrderId\":\"SO1\",\"orderLineId\":\"L1\"}"))
                .andExpect(status().isForbidden());
        assertThat(myntra.requests()).isEmpty();

        // no refused simulator call left a sync row behind
        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(0)));

        // callbacks on PRODUCTION require a configured key; without one every caller is refused
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":\"M\",\"callbackApiKey\":\"prod-cb-key\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .header("x-api-key", "prod-cb-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isOk());
        assertThat(JsonPath.<String>read(cipher.decrypt(ciphertext(connectionId)), "$.productionBaseUrl"))
                .isEqualTo("https://example.com");
    }

    @Test
    void mockifyCallbacksRequireConfiguredKeyAndRejectInactiveOrNonMyntraConnections() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Myn Cb " + suffix, "owner-cb-" + suffix + "@myn.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra Cb " + suffix, "CB-" + suffix);
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":\"M\",\"secretKey\":\"test-secret\",\"baseUrl\":\"" + myntra.baseUrl() + "\"}"))
                .andExpect(status().isOk());
        // MOCKIFY without a callback key is refused
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"merchantId\":\"M\",\"secretKey\":\"test-secret\",\"baseUrl\":\""
                                + myntra.baseUrl()
                                + "\",\"callbackApiKey\":\"cb-key-"
                                + suffix
                                + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));
        // duplicate body is acknowledged without creating a second event
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE"));
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(1)));
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());

        // a non-Myntra connection is indistinguishable from an unknown one
        String mockConnection = createActiveChannel(seller, "MOCK", "Mock Cb " + suffix, "MCB-" + suffix);
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + mockConnection)
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/channels/" + connectionId + "/status")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marketplace/myntra/callbacks/" + connectionId)
                        .header("x-api-key", "cb-key-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"a\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void genericMarketplaceEndpointsStillWorkForMyntraTokenGenerationAndRefresh() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Myn Gen " + suffix, "owner-gen-" + suffix + "@myn.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra Gen " + suffix, "GEN-" + suffix);
        mockMvc.perform(put(path(connectionId, "/credentials"))
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mockifyCredentials("test-secret-" + suffix, null)))
                .andExpect(status().isOk());

        // the shared /authenticate endpoint goes through the adapter and rotates tokens in a separate transaction
        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/authenticate")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authStatus").value("HEALTHY"));
        assertThat(JsonPath.<String>read(cipher.decrypt(ciphertext(connectionId)), "$.accessToken")).startsWith("acc-");

        // generic inventory push uses the adapter and the same batching rules
        myntra.reset();
        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/inventory/push")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"externalSkuId":"A","externalWarehouseId":"WH1","availableQuantity":4},
                                          {"externalSkuId":"B","externalWarehouseId":"WH1","availableQuantity":0}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(myntra.requestsTo("PUT", "/partner/v4/inventory/update")).hasSize(1);
        // token was already stored by /authenticate: not regenerated, and still intact after the push transaction
        assertThat(myntra.requestsTo("POST", "/authorization/generate_token")).isEmpty();
        assertThat(JsonPath.<String>read(cipher.decrypt(ciphertext(connectionId)), "$.accessToken")).startsWith("acc-");

        // dedicated refresh falls back to generate when the refresh token is rejected
        myntra.on("POST /authorization/refresh_token", 401, "{}");
        mockMvc.perform(post(path(connectionId, "/token/refresh")).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncStatus").value("SUCCEEDED"));
        assertThat(myntra.requestsTo("POST", "/authorization/refresh_token")).hasSize(1);
        assertThat(myntra.requestsTo("POST", "/authorization/generate_token")).hasSize(1);
        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items[?(@.operationType=='AUTH_REFRESH')].status").value("SUCCEEDED"));

        // generic fulfillment push is not supported for Myntra and says where to go instead
        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/orders/import")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalOrderId\":\"SO-1\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------------------------------------------
    // helpers

    private static String bearer(Session session) {
        return "Bearer " + session.token();
    }

    private static String path(String connectionId, String suffix) {
        return "/api/marketplace/myntra/connections/" + connectionId + suffix;
    }

    private String mockifyCredentials(String secret, String callbackKey) {
        return """
                {
                  "merchantId":"TEST-MERCHANT","secretKey":"%s","environment":"MOCKIFY","baseUrl":"%s",
                  "partnerStore":"Myntra","mockingPartnerName":"test-partner"%s
                }
                """.formatted(secret, myntra.baseUrl(), callbackKey == null ? "" : ",\"callbackApiKey\":\"" + callbackKey + "\"");
    }

    private String ciphertext(String connectionId) {
        return jdbc.queryForObject(
                "select credentials_ciphertext from channel_connections where id = ?", String.class, connectionId);
    }

    private String createActiveChannel(Session session, String type, String name, String externalId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"%s","displayName":"%s","externalAccountId":"%s"}
                                """.formatted(type, name, externalId)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + id + "/status")
                        .header("Authorization", bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private void createMapping(String url, Session session, String connectionId, String field, String external)
            throws Exception {
        mockMvc.perform(post(url)
                        .header("Authorization", bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelConnectionId\":\"%s\",\"%s\":\"%s\"}".formatted(connectionId, field, external)))
                .andExpect(status().isCreated());
    }

    private void receiveStock(String token, String skuId, String warehouseId, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skuId\":\"%s\",\"warehouseId\":\"%s\",\"quantity\":%d}".formatted(skuId, warehouseId, qty)))
                .andExpect(status().isCreated());
    }

    private String createOrder(String token, String channelId, String skuId, String warehouseId, int qty) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s","customerName":"Buyer",
                                  "shippingAddress":{"line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"},
                                  "currency":"INR",
                                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10.00,"discount":0,"tax":0}]
                                }
                                """.formatted(channelId, skuId, warehouseId, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createProduct(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createSku(String token, String productId, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerSkuCode\":\"%s\"}".formatted(code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createWarehouse(String token, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"%s","code":"%s","addressLine1":"12 Industrial Road",
                                  "city":"New Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String addMember(String ownerToken, String email) throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Member\",\"email\":\"%s\",\"password\":\"password1\"}".formatted(email)))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password1\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(login.getResponse().getContentAsString(), "$.accessToken");
    }

    private Session register(String companyName, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"%s","displayName":"Owner","email":"%s","password":"password1"}
                                """.formatted(companyName, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.user.tenantId"));
    }

    private record Session(String token, String tenantId) {
    }
}
