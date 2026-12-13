package com.kainazi.one.orderops;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
class OrderOpsFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void supportsFiltersBulkBatchesPicklistsExceptionsTimelineAndTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session sellerA = register("Ops A " + suffix, "owner-ops-a-" + suffix + "@ops.test");
        Session sellerB = register("Ops B " + suffix, "owner-ops-b-" + suffix + "@ops.test");

        String channelA = createChannel(sellerA.token(), "Myntra Ops A");
        String productA = createProduct(sellerA.token(), "Ops Tee");
        String skuA = createSku(sellerA.token(), productA, "OPS-SKU-1");
        String warehouseA = createWarehouse(sellerA.token(), "Ops WH", "OPS-WH");
        receiveStock(sellerA.token(), skuA, warehouseA, 20);

        String channelB = createChannel(sellerB.token(), "Myntra Ops B");
        String productB = createProduct(sellerB.token(), "Other");
        String skuB = createSku(sellerB.token(), productB, "OPS-SKU-1");
        String warehouseB = createWarehouse(sellerB.token(), "Other WH", "OPS-WH");
        receiveStock(sellerB.token(), skuB, warehouseB, 5);

        MvcResult created1 = mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelA, skuA, warehouseA, 2)))
                .andExpect(status().isCreated())
                .andReturn();
        String order1 = JsonPath.read(created1.getResponse().getContentAsString(), "$.id");
        String number1 = JsonPath.read(created1.getResponse().getContentAsString(), "$.internalOrderNumber");

        MvcResult created2 = mockMvc.perform(post("/api/orders")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelA, skuA, warehouseA, 3)))
                .andExpect(status().isCreated())
                .andReturn();
        String order2 = JsonPath.read(created2.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", bearer(sellerA))
                        .param("sku", "OPS-SKU-1")
                        .param("warehouseId", warehouseA)
                        .param("channelType", "MYNTRA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].channelType").value("MYNTRA"))
                .andExpect(jsonPath("$.items[0].slaState").value("NONE"));

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", bearer(sellerA))
                        .param("internalOrderId", number1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(order1));

        mockMvc.perform(post("/api/orders/bulk-preview")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s","%s"],"action":"CONFIRM"}
                                """.formatted(order1, order2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleCount").value(2));

        mockMvc.perform(post("/api/orders/bulk-action")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s"],"action":"CONFIRM"}
                                """.formatted(order1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].success").value(true));

        mockMvc.perform(post("/api/orders/bulk-action")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s","%s"],"action":"MOVE_TO_PROCESSING"}
                                """.formatted(order1, order2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(false));

        MvcResult batchCreated = mockMvc.perform(post("/api/order-ops/batches")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseId\":\"%s\"}".formatted(warehouseA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        String batchId = JsonPath.read(batchCreated.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/orders")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderIds\":[\"%s\",\"%s\"]}".formatted(order1, order2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders", hasSize(2)));

        MvcResult batch2 = mockMvc.perform(post("/api/order-ops/batches")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseId\":\"%s\"}".formatted(warehouseA)))
                .andExpect(status().isOk())
                .andReturn();
        String batch2Id = JsonPath.read(batch2.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/order-ops/batches/" + batch2Id + "/orders")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderIds\":[\"%s\"]}".formatted(order1)))
                .andExpect(status().isConflict());

        // order1 is PROCESSING (eligible); order2 remains NEW (excluded from outstanding picklist).
        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist")
                        .header("Authorization", bearer(sellerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines", hasSize(1)))
                .andExpect(jsonPath("$.lines[0].totalQuantity").value(2))
                .andExpect(jsonPath("$.lines[0].orderCount").value(1))
                .andExpect(jsonPath("$.lines[0].pickStatus").value("PENDING"));

        mockMvc.perform(get("/api/order-ops/batches/" + batchId + "/picklist.html")
                        .header("Authorization", bearer(sellerA)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Picklist")));

        mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","exceptionType":"INVENTORY_UNAVAILABLE","description":"Stock short"}
                                """.formatted(order2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));

        mockMvc.perform(get("/api/order-ops/exceptions")
                        .header("Authorization", bearer(sellerA))
                        .param("status", "OPEN")
                        .param("type", "INVENTORY_UNAVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalItems").value(1));

        mockMvc.perform(get("/api/order-ops/work-queues").header("Authorization", bearer(sellerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queues", hasSize(org.hamcrest.Matchers.greaterThanOrEqualTo(6))))
                .andExpect(jsonPath("$.queues[?(@.key=='open_exceptions')].count").value(org.hamcrest.Matchers.hasItem(1)));

        mockMvc.perform(get("/api/order-ops/work-queues").header("Authorization", bearer(sellerB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queues[?(@.key=='open_exceptions')].count").value(org.hamcrest.Matchers.hasItem(0)));

        String exceptionId = JsonPath.read(
                mockMvc.perform(get("/api/order-ops/exceptions")
                                .header("Authorization", bearer(sellerA))
                                .param("orderId", order2))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].id");

        mockMvc.perform(post("/api/order-ops/exceptions/" + exceptionId + "/resolve")
                        .header("Authorization", bearer(sellerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Restocked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mockMvc.perform(get("/api/order-ops/orders/" + order1)
                        .header("Authorization", bearer(sellerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeline", hasSize(org.hamcrest.Matchers.greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.batchId").value(batchId));

        mockMvc.perform(get("/api/order-ops/batches/" + batchId).header("Authorization", bearer(sellerB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/orders/" + order1).header("Authorization", bearer(sellerB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/order-ops/batches/" + batchId + "/orders/" + order2)
                        .header("Authorization", bearer(sellerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders", hasSize(1)));
    }


    private record Session(String token) {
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
        return new Session(JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken"));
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
}
