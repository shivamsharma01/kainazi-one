package com.kainazi.one.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * Assignment O / Fable F-55: tenant-scoped exception channel refs, batch removeOrder activity,
 * and package dispatch must not leak or mutate across tenants.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TenantIsolationSecurityFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void exceptionChannelOrderBatchRemoveAndDispatchStayTenantScoped() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session tenantA = register("Iso A " + suffix, "owner-iso-a-" + suffix + "@iso.test");
        Session tenantB = register("Iso B " + suffix, "owner-iso-b-" + suffix + "@iso.test");

        String channelA = createChannel(tenantA.token(), "Channel A");
        String channelB = createChannel(tenantB.token(), "Channel B");
        String productA = createProduct(tenantA.token(), "Iso Tee");
        String skuA = createSku(tenantA.token(), productA, "ISO-SKU-" + suffix);
        String warehouseA = createWarehouse(tenantA.token(), "Iso WH", "ISO-WH-" + suffix);
        receive(tenantA.token(), skuA, warehouseA, 20);

        String productB = createProduct(tenantB.token(), "Other Tee");
        String skuB = createSku(tenantB.token(), productB, "ISO-SKU-B-" + suffix);
        String warehouseB = createWarehouse(tenantB.token(), "Other WH", "ISO-WH-B-" + suffix);
        receive(tenantB.token(), skuB, warehouseB, 5);

        String orderA = createAndConfirmOrder(tenantA.token(), channelA, skuA, warehouseA, 2);
        String orderB = createAndConfirmOrder(tenantB.token(), channelB, skuB, warehouseB, 1);
        String orderA2 = createOrder(tenantA.token(), channelA, skuA, warehouseA, 1);

        // ---- O1: exception channelConnectionId / orderId tenant checks ----
        mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "channelConnectionId":"%s",
                                  "exceptionType":"INVENTORY_UNAVAILABLE",
                                  "description":"Same-tenant channel ok"
                                }
                                """.formatted(orderA, channelA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channelConnectionId").value(channelA));

        mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "channelConnectionId":"%s",
                                  "exceptionType":"FULFILLMENT_FAILED",
                                  "description":"Cross-tenant channel"
                                }
                                """.formatted(orderA, channelB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "channelConnectionId":"%s",
                                  "exceptionType":"FULFILLMENT_FAILED",
                                  "description":"Unknown channel"
                                }
                                """.formatted(orderA, UUID.randomUUID())))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId":"%s",
                                  "exceptionType":"FULFILLMENT_FAILED",
                                  "description":"Foreign order"
                                }
                                """.formatted(orderB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exceptionType":"OTHER",
                                  "description":"No channel or order is allowed"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channelConnectionId").value(org.hamcrest.Matchers.nullValue()));

        Integer exceptionCountA = jdbc.queryForObject(
                "SELECT COUNT(*) FROM order_exceptions WHERE tenant_id = ?", Integer.class, tenantA.tenantId());
        // same-tenant + no-channel; failed attempts must not insert
        assertThat(exceptionCountA).isEqualTo(2);

        // ---- O2: removeOrder authorization + no activity on failure ----
        MvcResult batchCreated = mockMvc.perform(post("/api/order-ops/batches")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseId\":\"%s\"}".formatted(warehouseA)))
                .andExpect(status().isOk())
                .andReturn();
        String batchId = JsonPath.read(batchCreated.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/orders")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderIds\":[\"%s\"]}".formatted(orderA)))
                .andExpect(status().isOk());

        long activityBefore = countActivity(tenantA.tenantId(), orderA);

        mockMvc.perform(delete("/api/order-ops/batches/" + batchId + "/orders/" + orderB)
                        .header("Authorization", "Bearer " + tenantA.token()))
                .andExpect(status().isNotFound());
        assertThat(countActivity(tenantA.tenantId(), orderB)).isZero();
        assertThat(countActivity(tenantA.tenantId(), orderA)).isEqualTo(activityBefore);

        mockMvc.perform(delete("/api/order-ops/batches/" + batchId + "/orders/" + orderA2)
                        .header("Authorization", "Bearer " + tenantA.token()))
                .andExpect(status().isNotFound());
        assertThat(countRemovedFromBatchEvents(tenantA.tenantId(), orderA2)).isZero();

        mockMvc.perform(delete("/api/order-ops/batches/" + batchId + "/orders/" + orderA)
                        .header("Authorization", "Bearer " + tenantA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders", hasSize(0)));
        assertThat(countRemovedFromBatchEvents(tenantA.tenantId(), orderA)).isEqualTo(1);

        mockMvc.perform(delete("/api/order-ops/batches/" + batchId + "/orders/" + orderA)
                        .header("Authorization", "Bearer " + tenantB.token()))
                .andExpect(status().isNotFound());

        // ---- O3: dispatch package ownership ----
        String fulfillmentId = createFulfillmentThroughPacked(tenantA.token(), orderA);
        String packageId = firstPackage(tenantA.token(), fulfillmentId);

        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + tenantB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());

        assertThat(countShipmentsForPackage(packageId)).isZero();

        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"carrierName\":\"Mock\",\"trackingNumber\":\"AWB-ISO-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packageId").value(packageId));
        assertThat(countShipmentsForPackage(packageId)).isEqualTo(1);

        // Already dispatched in tenant A: tenant B must still see 404, not a cross-tenant 409.
        mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + tenantB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        assertThat(countShipmentsForPackage(packageId)).isEqualTo(1);

        mockMvc.perform(post("/api/packages/" + UUID.randomUUID() + "/dispatch")
                        .header("Authorization", "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    private long countActivity(String tenantId, String orderId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM order_activity_events WHERE tenant_id = ? AND order_id = ?",
                Integer.class,
                tenantId,
                orderId);
        return count == null ? 0 : count;
    }

    private long countRemovedFromBatchEvents(String tenantId, String orderId) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM order_activity_events
                WHERE tenant_id = ? AND order_id = ? AND event_type = 'ORDER_REMOVED_FROM_BATCH'
                """,
                Integer.class,
                tenantId,
                orderId);
        return count == null ? 0 : count;
    }

    private long countShipmentsForPackage(String packageId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM shipments WHERE package_id = ?", Integer.class, packageId);
        return count == null ? 0 : count;
    }

    private String createFulfillmentThroughPacked(String token, String orderId) throws Exception {
        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = ff.getResponse().getContentAsString();
        String fulfillmentId = JsonPath.read(body, "$.id");
        String pickTaskId = JsonPath.read(body, "$.pickTasks[0].id");
        int requested = JsonPath.read(body, "$.pickTasks[0].requestedQuantity");
        String itemId = JsonPath.read(body, "$.items[0].id");

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":%d}".formatted(requested)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"ISO-BOX\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":%d}".formatted(itemId, requested)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return fulfillmentId;
    }

    private String firstPackage(String token, String fulfillmentId) throws Exception {
        MvcResult detail = mockMvc.perform(get("/api/fulfillments/" + fulfillmentId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(detail.getResponse().getContentAsString(), "$.packages[0].id");
    }

    private String createAndConfirmOrder(String token, String channel, String sku, String warehouse, int qty)
            throws Exception {
        String orderId = createOrder(token, channel, sku, warehouse, qty);
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        return orderId;
    }

    private String createOrder(String token, String channel, String sku, String warehouse, int qty) throws Exception {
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
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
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
