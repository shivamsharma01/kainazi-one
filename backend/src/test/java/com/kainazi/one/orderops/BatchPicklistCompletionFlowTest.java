package com.kainazi.one.orderops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class BatchPicklistCompletionFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderActivityEventRepository activityEvents;

    @Test
    void picklistReflectsOutstandingPickAcrossWavesShortPickCancelAndSameSkuOrders() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Picklist Qty " + suffix, "owner-plq-" + suffix + "@ops.test");

        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "PLQ-SKU");
        String warehouse = createWarehouse(seller.token(), "North", "PLQ-WH");
        receiveStock(seller.token(), sku, warehouse, 40);

        String orderA = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 5);
        String orderB = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 4);
        String orderNew = createOrder(seller.token(), channel, sku, warehouse, 7);
        String orderCancel = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 3);

        String batchId = createBatch(seller.token(), warehouse);
        addOrders(seller.token(), batchId, orderA, orderB, orderNew, orderCancel);

        // Fresh confirmed orders: outstanding = ordered (NEW excluded).
        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines", hasSize(1)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(12))
                .andExpect(jsonPath("$.lines[0].orderCount").value(3))
                .andExpect(jsonPath("$.lines[0].pickStatus").value("PENDING"));

        mockMvc.perform(post("/api/orders/" + orderCancel + "/cancel")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer cancelled\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(9))
                .andExpect(jsonPath("$.lines[0].orderCount").value(2));

        // Create wave for order A (5).
        MvcResult ffA = mockMvc.perform(post("/api/orders/" + orderA + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentA = JsonPath.read(ffA.getResponse().getContentAsString(), "$.id");
        String pickA = JsonPath.read(ffA.getResponse().getContentAsString(), "$.pickTasks[0].id");

        // Unpicked wave still counts as outstanding.
        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(9));

        // Partial pick 2 of 5 → outstanding 3 on A + 4 on B = 7.
        mockMvc.perform(post("/api/pick-tasks/" + pickA + "/pick")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(7));

        // Short-pick complete (clamp) → picked 2, residual outstanding 3 + 4 = 7 still
        // (2 picked counted; 3 residual + 4 order B).
        mockMvc.perform(post("/api/pick-tasks/" + pickA + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(7));

        // Residual wave for remaining 3 on A.
        MvcResult residual = mockMvc.perform(post("/api/orders/" + orderA + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].requestedQuantity").value(3))
                .andReturn();
        String pickResidual = JsonPath.read(residual.getResponse().getContentAsString(), "$.pickTasks[0].id");

        mockMvc.perform(post("/api/pick-tasks/" + pickResidual + "/pick")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickResidual + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        // Order A fully picked (5); order B still 4.
        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(4))
                .andExpect(jsonPath("$.lines[0].orderCount").value(1));

        // Cancel open wave on B after creating it → cancelled work excluded; B outstanding returns to 4.
        MvcResult ffB = mockMvc.perform(post("/api/orders/" + orderB + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentB = JsonPath.read(ffB.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/fulfillments/" + fulfillmentB + "/cancel")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Wrong wave\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(4));

        // Finish B completely → empty picklist (no outstanding).
        MvcResult ffB2 = mockMvc.perform(post("/api/orders/" + orderB + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String pickB = JsonPath.read(ffB2.getResponse().getContentAsString(), "$.pickTasks[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pickB + "/pick")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":4}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickB + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines", hasSize(0)));

        // First wave id still referenced for clarity in logs; unused after short-pick path.
        assertThat(fulfillmentA).isNotBlank();
    }

    @Test
    void picklistHtmlAndJsonPersistPicklistGeneratedExactlyOncePerCall() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Picklist Act " + suffix, "owner-pla-" + suffix + "@ops.test");
        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "PLA-SKU");
        String warehouse = createWarehouse(seller.token(), "North", "PLA-WH");
        receiveStock(seller.token(), sku, warehouse, 5);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        String batchId = createBatch(seller.token(), warehouse);
        addOrders(seller.token(), batchId, orderId);

        long before = activityEvents.countByTenantIdAndEventType(seller.tenantId(), "PICKLIST_GENERATED");

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(2));

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist.html")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("Outstanding pick quantities")));

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist.html")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        long after = activityEvents.countByTenantIdAndEventType(seller.tenantId(), "PICKLIST_GENERATED");
        assertThat(after - before).isEqualTo(3);

        List<OrderActivityEvent> events =
                activityEvents.findByTenantIdAndEventTypeOrderByCreatedAtAsc(seller.tenantId(), "PICKLIST_GENERATED");
        assertThat(events).hasSizeGreaterThanOrEqualTo(3);
        assertThat(events.get(events.size() - 1).getMetadataJson()).contains(batchId);
    }

    @Test
    void batchCompleteRejectsEmptyUnstartedOutstandingAndCancelledWorkButAllowsFinished() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Batch Complete " + suffix, "owner-bc-" + suffix + "@ops.test");
        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "BC-SKU");
        String warehouse = createWarehouse(seller.token(), "North", "BC-WH");
        receiveStock(seller.token(), sku, warehouse, 20);

        // Empty OPEN batch cannot complete.
        String emptyBatch = createBatch(seller.token(), warehouse);
        mockMvc.perform(post("/api/order-ops/batches/" + emptyBatch + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        String batchId = createBatch(seller.token(), warehouse);
        addOrders(seller.token(), batchId, orderId);

        // OPEN with orders but not started → 409.
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/start")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        // Started but no fulfillment pick work → 409.
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");

        // Outstanding pick remains → 409.
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/cancel")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"abort\"}"))
                .andExpect(status().isOk());

        // Cancelled work only → still no finished pick work + outstanding returns → 409.
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        MvcResult ff2 = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String pick2 = JsonPath.read(ff2.getResponse().getContentAsString(), "$.pickTasks[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pick2 + "/pick")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pick2 + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        // pickTaskId from cancelled wave unused after cancel.
        assertThat(pickTaskId).isNotBlank();
    }

    @Test
    void concurrentCompleteAttemptsSerializeWithoutDoubleSuccess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Batch Race " + suffix, "owner-br-" + suffix + "@ops.test");
        String channel = createChannel(seller.token(), "Myntra");
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "BR-SKU");
        String warehouse = createWarehouse(seller.token(), "North", "BR-WH");
        receiveStock(seller.token(), sku, warehouse, 5);
        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 1);
        String batchId = createBatch(seller.token(), warehouse);
        addOrders(seller.token(), batchId, orderId);
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/start")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String pick = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pick + "/pick")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pick + "/complete")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Integer> complete = () -> mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/complete")
                        .header("Authorization", bearer(seller)))
                .andReturn()
                .getResponse()
                .getStatus();
        Future<Integer> a = pool.submit(complete);
        Future<Integer> b = pool.submit(complete);
        int statusA = a.get(60, TimeUnit.SECONDS);
        int statusB = b.get(60, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertThat(List.of(statusA, statusB)).contains(200);
        assertThat(statusA == 200 && statusB == 200).isFalse();
        mockMvc.perform(get("/api/order-ops/batches/" + batchId).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.batch.status").value("COMPLETED"));
    }

    private String bearer(Session session) {
        return "Bearer " + session.token();
    }

    private Session register(String company, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"%s","displayName":"Owner","email":"%s","password":"password1"}
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                UUID.fromString(JsonPath.read(body, "$.user.tenantId").toString()));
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
                                  "name":"%s",
                                  "code":"%s",
                                  "addressLine1":"12 Industrial Road",
                                  "city":"New Delhi",
                                  "state":"Delhi",
                                  "postalCode":"110001",
                                  "country":"India"
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void receiveStock(String token, String skuId, String warehouseId, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(skuId, warehouseId, qty)))
                .andExpect(status().isCreated());
    }

    private String createOrder(String token, String channelId, String skuId, String warehouseId, int qty)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelId, skuId, warehouseId, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createAndConfirmOrder(String token, String channelId, String skuId, String warehouseId, int qty)
            throws Exception {
        String orderId = createOrder(token, channelId, skuId, warehouseId, qty);
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        return orderId;
    }

    private String createBatch(String token, String warehouseId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/order-ops/batches")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseId\":\"%s\"}".formatted(warehouseId)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void addOrders(String token, String batchId, String... orderIds) throws Exception {
        String joined = String.join("\",\"", orderIds);
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderIds\":[\"" + joined + "\"]}"))
                .andExpect(status().isOk());
    }

    private String orderJson(String channelId, String skuId, String warehouseId, int qty) {
        return """
                {
                  "channelConnectionId":"%s",
                  "customerName":"Buyer",
                  "shippingAddress":{"line1":"1 Main","city":"Delhi","state":"DL","postalCode":"110001","country":"IN"},
                  "currency":"INR",
                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10.00,"discount":0,"tax":0}]
                }
                """.formatted(channelId, skuId, warehouseId, qty);
    }

    private record Session(String token, UUID tenantId) {
    }
}
