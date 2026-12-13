package com.kainazi.one.fulfillment;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class FulfillmentFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fulfillsConfirmedOrderThroughPickPackDispatchAndProtectsInventory() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Fulfill A " + suffix, "owner-ff-" + suffix + "@ff.test");
        Session other = register("Fulfill B " + suffix, "owner-ff-b-" + suffix + "@ff.test");

        mockMvc.perform(get("/api/fulfillments")).andExpect(status().isUnauthorized());

        String channel = createChannel(seller.token(), "Myntra FF");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FF-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FF");
        receive(seller.token(), sku, warehouse, 10);

        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 4);
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(4))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(6));

        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.pickTasks", hasSize(1)))
                .andReturn();
        String fulfillmentId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String fulfillmentItemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pickedQuantity").value(3))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORT"));

        // F-04: shortfall released from reservation; outstanding freed for a later wave.
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(3))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(7));

        mockMvc.perform(get("/api/fulfillments/" + fulfillmentId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PICKED"))
                .andExpect(jsonPath("$.items[0].pickedQuantity").value(3))
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(3));

        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-1\",\"weightKg\":1.5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentItemId":"%s","quantity":2}
                                """.formatted(fulfillmentItemId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items", hasSize(1)));

        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKED"));

        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"carrierName\":\"Delhivery\",\"trackingNumber\":\"TRK-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(8))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(1))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(7));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PARTIALLY_FULFILLED"));

        // pack remaining picked qty and dispatch
        MvcResult pkg2 = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-2\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String package2 = JsonPath.read(pkg2.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + package2 + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentItemId":"%s","quantity":1}
                                """.formatted(fulfillmentItemId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + package2 + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/packages/" + package2 + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(7))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(7));

        // Residual wave for the short-picked unit.
        MvcResult ff2 = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(1))
                .andReturn();
        String fulfillment2 = JsonPath.read(ff2.getResponse().getContentAsString(), "$.id");
        String pick2 = JsonPath.read(ff2.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String item2 = JsonPath.read(ff2.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(1));

        mockMvc.perform(post("/api/pick-tasks/" + pick2 + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pick2 + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        MvcResult pkg3 = mockMvc.perform(post("/api/fulfillments/" + fulfillment2 + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-3\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String package3 = JsonPath.read(pkg3.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + package3 + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":1}".formatted(item2)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + package3 + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/packages/" + package3 + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("FULFILLED"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(6))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(6));

        mockMvc.perform(get("/api/fulfillments/" + fulfillmentId).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void filtersFulfillmentsByWarehouseBeforePaginationWithAccurateTotals() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF WH " + suffix, "owner-ff-wh-" + suffix + "@ff.test");

        String channel = createChannel(seller.token(), "Myntra WH");
        String product = createProduct(seller.token(), "Tee WH");
        String sku = createSku(seller.token(), product, "FF-WH-SKU");
        String warehouseA = createWarehouse(seller.token(), "Delhi A", "DEL-A");
        String warehouseB = createWarehouse(seller.token(), "Delhi B", "DEL-B");
        receive(seller.token(), sku, warehouseA, 5);
        receive(seller.token(), sku, warehouseB, 5);

        String orderA = createAndConfirmOrder(seller.token(), channel, sku, warehouseA, 1);
        String orderB = createAndConfirmOrder(seller.token(), channel, sku, warehouseB, 1);
        mockMvc.perform(post("/api/orders/" + orderA + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/orders/" + orderB + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .param("warehouseId", warehouseA)
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        mockMvc.perform(get("/api/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .param("warehouseId", warehouseB)
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalItems").value(1));

        mockMvc.perform(get("/api/shipments")
                        .header("Authorization", "Bearer " + seller.token())
                        .param("q", "NO-SUCH-AWB"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void allowsSecondFulfillmentForOutstandingQuantityAfterPartialWave() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Wave " + suffix, "owner-wave-" + suffix + "@ff.test");
        String channel = createChannel(seller.token(), "Myntra Wave");
        String product = createProduct(seller.token(), "Wave Tee");
        String sku = createSku(seller.token(), product, "WAVE-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-WAVE");
        receive(seller.token(), sku, warehouse, 10);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 4);
        MvcResult order = mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andReturn();
        String orderItemId = JsonPath.read(order.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"orderItemId":"%s","quantity":2}]}
                                """.formatted(orderItemId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(2));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        // Second wave for remaining outstanding quantity must succeed (F-03).
        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"orderItemId":"%s","quantity":2}]}
                                """.formatted(orderItemId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(2));

        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
    }

    @Test
    void residualWaveAfterShortPickRejectsWhenAvailableStockIsGone() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Short Stock " + suffix, "owner-ffss-" + suffix + "@ff.test");
        String channel = createChannel(seller.token(), "Myntra SS");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFSS-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FFSS");
        receive(seller.token(), sku, warehouse, 5);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 5);

        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String itemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORT"));
        // Shortfall of 2 released → available 2; consume available into another order so residual cannot reserve.
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(3))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(2));

        String blocker = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(0));

        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/fulfillments/" + fulfillmentId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PICKED"))
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(3));
        mockMvc.perform(get("/api/orders/" + blocker).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        // Original short-picked units remain packable.
        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-SS\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":3}".formatted(itemId)))
                .andExpect(status().isCreated());
    }

    private String createAndConfirmOrder(String token, String channel, String sku, String warehouse, int qty)
            throws Exception {
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                  },
                                  "currency":"INR",
                                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10,"discount":0,"tax":0}]
                                }
                                """.formatted(channel, sku, warehouse, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        return orderId;
    }

    private void receive(String token, String skuId, String warehouseId, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(skuId, warehouseId, qty)))
                .andExpect(status().isCreated());
    }

    private String createChannel(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"%s"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private String createProduct(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createSku(String token, String productId, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerSkuCode":"%s"}
                                """.formatted(code)))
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

    private Session register(String companyName, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "%s",
                                  "displayName": "Owner",
                                  "email": "%s",
                                  "password": "password1"
                                }
                                """.formatted(companyName, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.user.tenantId"));
    }

    private record Session(String token, String tenantId) {
    }
}
