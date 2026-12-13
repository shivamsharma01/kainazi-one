package com.kainazi.one.fulfillment;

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
class FulfillmentCancelFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void cancelsOpenFulfillmentReleasesReservationAndAllowsReplacementWave() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Cancel " + suffix, "owner-ffc-" + suffix + "@ff.test");
        Session other = register("FF Cancel B " + suffix, "owner-ffc-b-" + suffix + "@ff.test");

        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFC-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FFC");
        receive(seller.token(), sku, warehouse, 5);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 3);

        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Wrong wave\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(5));

        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(3));

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsCancelAfterDispatchAndAllowsCancelOfSiblingWave() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Cancel2 " + suffix, "owner-ffc2-" + suffix + "@ff.test");

        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFC2-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FFC2");
        receive(seller.token(), sku, warehouse, 6);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 4);

        MvcResult ff1 = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"orderItemId\":\"%s\",\"quantity\":2}]}"
                                .formatted(orderItemId(seller.token(), orderId))))
                .andExpect(status().isCreated())
                .andReturn();
        String ff1Id = JsonPath.read(ff1.getResponse().getContentAsString(), "$.id");
        String pick1 = JsonPath.read(ff1.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String item1 = JsonPath.read(ff1.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pick1 + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pick1 + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + ff1Id + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-A\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":2}".formatted(item1)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/fulfillments/" + ff1Id + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        MvcResult ff2 = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(2))
                .andReturn();
        String ff2Id = JsonPath.read(ff2.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/fulfillments/" + ff2Id + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Not needed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PARTIALLY_FULFILLED"));
        mockMvc.perform(get("/api/fulfillments/" + ff2Id).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/fulfillments/" + ff1Id).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("DISPATCHED"));
    }

    @Test
    void cancelsPackedShortPickReleasesReservationWithoutChangingOnHandAndAllowsReplacementWave() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Cancel Short Pack " + suffix, "owner-ffcsp-" + suffix + "@ff.test");

        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFCSP-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FFCSP");
        receive(seller.token(), sku, warehouse, 10);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 10);

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(10))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(0));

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
                        .content("{\"quantity\":7}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORT"));
        // Shortfall of 3 released; 7 remain reserved for the packed wave.
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(7))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(3));

        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-SHORT-PACK\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":7}".formatted(itemId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKED"));
        mockMvc.perform(get("/api/fulfillments/" + fulfillmentId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PACKED"));

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Packed wrong wave\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Reservation release only — onHand unchanged (no physical restock movement).
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(10));
        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        MvcResult replacement = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(10))
                .andReturn();
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(10))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(0));

        String replacementFf = JsonPath.read(replacement.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get("/api/fulfillments/" + fulfillmentId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/fulfillments/" + replacementFf).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    void cancelsAfterZeroPickCompleteReleasesNothingExtraAndAllowsFullReplacementWave() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Cancel Zero " + suffix, "owner-ffcz-" + suffix + "@ff.test");

        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFCZ-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FFCZ");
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

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORT"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(5))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(5));
        mockMvc.perform(get("/api/fulfillments/" + fulfillmentId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PICKED"))
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].pickedQuantity").value(0));

        // Cannot pack zero-picked lines; cancel the PICKED (empty) fulfillment instead.
        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-ZERO\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Nothing picked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(5))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(5));

        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(5));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(5))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(0));
    }

    @Test
    void cancelsDuringPackingAndKeepsOrderProcessableWithoutCancellingOrder() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Cancel Pack " + suffix, "owner-ffcp-" + suffix + "@ff.test");

        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFCP-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-FFCP");
        receive(seller.token(), sku, warehouse, 4);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);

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
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-PACK\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":2}".formatted(itemId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Wrong carton\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("PROCESSING"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(4));

        mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(2));
    }

    private String orderItemId(String token, String orderId) throws Exception {
        MvcResult order = mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(order.getResponse().getContentAsString(), "$.items[0].id");
    }

    private Session register(String company, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "%s",
                                  "displayName": "Owner",
                                  "email": "%s",
                                  "password": "password1"
                                }
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return new Session(JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken"));
    }

    private String createChannel(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"%s","externalAccountId":"%s"}
                                """.formatted(name, UUID.randomUUID())))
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
                                  "name":"%s","code":"%s","addressLine1":"1 Road",
                                  "city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void receive(String token, String skuId, String warehouseId, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d,"reason":"seed"}
                                """.formatted(skuId, warehouseId, qty)))
                .andExpect(status().isCreated());
    }

    private String createAndConfirmOrder(String token, String channelId, String skuId, String warehouseId, int qty)
            throws Exception {
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s",
                                  "orderDate":"%s",
                                  "customerName":"Buyer",
                                  "currency":"INR",
                                  "shippingAddress":{"line1":"1","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"},
                                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":"10.00"}]
                                }
                                """.formatted(channelId, java.time.Instant.now(), skuId, warehouseId, qty)))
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

    private record Session(String token) {
    }
}
