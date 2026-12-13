package com.kainazi.one.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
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

/**
 * Assignment V — F-50 / F-51 / P3-8: catalog, channel, and warehouse eligibility.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class EligibilityLifecycleFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void productArchiveChannelAndWarehouseEligibility() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Elig " + suffix, "owner-elig-" + suffix + "@elig.test");

        String channel = createActiveChannel(seller.token(), "Chan " + suffix);
        String product = createProduct(seller.token(), "Elig Prod");
        String skuA = createSku(seller.token(), product, "ELIG-A-" + suffix);
        String skuB = createSku(seller.token(), product, "ELIG-B-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WH", "WH-" + suffix);
        String emptyWarehouse = createWarehouse(seller.token(), "Empty", "EMP-" + suffix);
        receive(seller.token(), skuA, warehouse, 10);

        // Active channel + active SKU order succeeds.
        MvcResult orderOk = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channel, skuA, warehouse, 2, "10.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andReturn();
        String existingOrderId = JsonPath.read(orderOk.getResponse().getContentAsString(), "$.id");
        int ordersBeforeInactive = countOrders(seller.token());

        // F-51: inactive channel → 409, no order/reservation side effects.
        mockMvc.perform(patch("/api/channels/" + channel + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channel, skuA, warehouse, 1, "10.00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error", containsString("ACTIVE")));
        assertThat(countOrders(seller.token())).isEqualTo(ordersBeforeInactive);
        mockMvc.perform(get("/api/orders/" + existingOrderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEW"));
        mockMvc.perform(patch("/api/channels/" + channel + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        // F-50: archive product cascades SKUs; new orders/reserves rejected; history intact.
        mockMvc.perform(patch("/api/products/" + product + "/archive")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        mockMvc.perform(get("/api/skus/" + skuA).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        mockMvc.perform(get("/api/skus/" + skuB).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channel, skuA, warehouse, 1, "10.00")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"referenceId":"elig-%s"}
                                """.formatted(skuA, warehouse, suffix)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/orders/" + existingOrderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10));

        // Archived SKU write-off still allowed (F-26 / P3-8 preserve corrective ops).
        mockMvc.perform(post("/api/inventory/write-off")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skuId":"%s",
                                  "warehouseId":"%s",
                                  "quantity":1,
                                  "referenceId":"elig-wo-%s",
                                  "reason":"Damaged archived unit"
                                }
                                """.formatted(skuA, warehouse, suffix)))
                .andExpect(status().isCreated());

        // P3-8: cannot deactivate warehouse with remaining on-hand.
        mockMvc.perform(patch("/api/warehouses/" + warehouse + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("on-hand")));

        // Empty unused warehouse can be deactivated; inactive rejects new stock.
        mockMvc.perform(patch("/api/warehouses/" + emptyWarehouse + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        String liveProduct = createProduct(seller.token(), "Live Prod");
        String liveSku = createSku(seller.token(), liveProduct, "LIVE-" + suffix);
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(liveSku, emptyWarehouse)))
                .andExpect(status().isBadRequest());

        // Reservation blocks deactivation.
        String resWh = createWarehouse(seller.token(), "Res WH", "RES-" + suffix);
        receive(seller.token(), liveSku, resWh, 5);
        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":2,"referenceId":"elig-res-%s"}
                                """.formatted(liveSku, resWh, suffix)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/warehouses/" + resWh + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("reservation")));

        // Open fulfillment work blocks deactivation.
        String ffWh = createWarehouse(seller.token(), "FF WH", "FF-" + suffix);
        receive(seller.token(), liveSku, ffWh, 5);
        MvcResult ffOrder = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channel, liveSku, ffWh, 2, "10.00")))
                .andExpect(status().isCreated())
                .andReturn();
        String ffOrderId = JsonPath.read(ffOrder.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/orders/" + ffOrderId + "/confirm")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/" + ffOrderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/warehouses/" + ffWh + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("fulfillment")));
    }

    private int countOrders(String token) throws Exception {
        MvcResult page = mockMvc.perform(get("/api/orders?page=0&size=100").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(page.getResponse().getContentAsString(), "$.totalItems");
    }

    private String orderJson(String channelId, String skuId, String warehouseId, int qty, String price) {
        return """
                {
                  "channelConnectionId":"%s",
                  "customerName":"Buyer",
                  "shippingAddress":{
                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                  },
                  "currency":"INR",
                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":%s,"discount":0,"tax":0}]
                }
                """.formatted(channelId, skuId, warehouseId, qty, price);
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

    private String createActiveChannel(String token, String name) throws Exception {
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
                                  "name":"%s","code":"%s","addressLine1":"1 Rd",
                                  "city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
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
                                  "companyName":"%s","displayName":"Owner",
                                  "email":"%s","password":"password1"
                                }
                                """.formatted(companyName, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return new Session(JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken"));
    }

    private record Session(String token) {
    }
}
