package com.kainazi.one.order;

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
class OrderFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesOrdersReservationsBulkActionsAndTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session sellerA = register("Orders A " + suffix, "owner-a-" + suffix + "@orders.test");
        Session sellerB = register("Orders B " + suffix, "owner-b-" + suffix + "@orders.test");

        mockMvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());

        String channelA = createChannel(sellerA.token(), "Myntra A");
        String productA = createProduct(sellerA.token(), "Black Tee");
        String skuA = createSku(sellerA.token(), productA, "ORD-SKU-M");
        String warehouseA = createWarehouse(sellerA.token(), "Delhi", "DEL-ORD");
        receiveStock(sellerA.token(), skuA, warehouseA, 5);

        String channelB = createChannel(sellerB.token(), "Myntra B");
        String productB = createProduct(sellerB.token(), "Other Tee");
        String skuB = createSku(sellerB.token(), productB, "ORD-SKU-M");
        String warehouseB = createWarehouse(sellerB.token(), "Other", "DEL-ORD");
        receiveStock(sellerB.token(), skuB, warehouseB, 5);

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-a-%s@orders.test",
                                  "displayName": "Member A",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());
        String memberToken = login("member-a-" + suffix + "@orders.test", "password1");

        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelA, skuA, warehouseA, 2, "10.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.orderSource").value("MANUAL"))
                .andExpect(jsonPath("$.items[0].sellerSkuCode").value("ORD-SKU-M"))
                .andExpect(jsonPath("$.items[0].productName").value("Black Tee"))
                .andExpect(jsonPath("$.totalAmount").value(20.0))
                .andReturn();
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String orderNumber = JsonPath.read(created.getResponse().getContentAsString(), "$.internalOrderNumber");

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].warehouseName").value("Delhi"));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].availableQuantity").value(5));

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.reservations", hasSize(1)))
                .andExpect(jsonPath("$.reservations[0].quantity").value(2));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(5))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(2))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(3));

        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/orders/" + orderId + "/history")
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].newStatus").value("CONFIRMED"));

        String lowStockOrder = JsonPath.read(
                mockMvc.perform(post("/api/orders")
                                .header("Authorization", "Bearer " + sellerA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(orderJson(channelA, skuA, warehouseA, 4, "10.00")))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");

        mockMvc.perform(post("/api/orders/" + lowStockOrder + "/confirm")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/orders/" + lowStockOrder)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEW"));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(2));

        String holdOrder = JsonPath.read(
                mockMvc.perform(post("/api/orders")
                                .header("Authorization", "Bearer " + sellerA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(orderJson(channelA, skuA, warehouseA, 1, "8.00")))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");
        mockMvc.perform(post("/api/orders/" + holdOrder + "/hold")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Payment pending\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_HOLD"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(2));
        mockMvc.perform(post("/api/orders/" + holdOrder + "/confirm")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(3));

        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer cancelled\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(1));

        String bulkOne = JsonPath.read(
                mockMvc.perform(post("/api/orders")
                                .header("Authorization", "Bearer " + sellerA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(orderJson(channelA, skuA, warehouseA, 1, "5.00")))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");
        String bulkTwo = JsonPath.read(
                mockMvc.perform(post("/api/orders")
                                .header("Authorization", "Bearer " + sellerA.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(orderJson(channelA, skuA, warehouseA, 99, "5.00")))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");

        mockMvc.perform(post("/api/orders/bulk-action")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s","%s"],"action":"CONFIRM"}
                                """.formatted(bulkOne, bulkTwo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(2)))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(false));

        mockMvc.perform(get("/api/orders?q=" + orderNumber)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].internalOrderNumber").value(orderNumber));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelA, skuB, warehouseB, 1, "10.00")))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelB, skuB, warehouseB, 1, "10.00")))
                .andExpect(status().isCreated());
    }

    @Test
    void duplicateExternalOrderIdConflictsWithoutPartialInsert() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Orders Dup " + suffix, "owner-dup-" + suffix + "@orders.test");
        String channel = createChannel(seller.token(), "Myntra Dup");
        String product = createProduct(seller.token(), "Dup Tee");
        String sku = createSku(seller.token(), product, "DUP-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "Dup WH", "DUP-" + suffix);
        receiveStock(seller.token(), sku, warehouse, 5);

        String body = """
                {
                  "channelConnectionId":"%s",
                  "externalOrderId":"EXT-%s",
                  "customerName":"Buyer",
                  "shippingAddress":{
                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                  },
                  "currency":"INR",
                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":1,"unitPrice":10,"discount":0,"tax":0}]
                }
                """.formatted(channel, suffix, sku, warehouse);

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("An order with that external id already exists for this channel"));

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));
    }

    private String orderJson(String channelId, String skuId, String warehouseId, int qty, String price) {
        return """
                {
                  "channelConnectionId":"%s",
                  "customerName":"Buyer",
                  "shippingAddress":{
                    "line1":"1 Road",
                    "city":"Delhi",
                    "state":"Delhi",
                    "postalCode":"110001",
                    "country":"India"
                  },
                  "currency":"INR",
                  "items":[
                    {"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":%s,"discount":0,"tax":0}
                  ]
                }
                """.formatted(channelId, skuId, warehouseId, qty, price);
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

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private record Session(String token, String tenantId) {
    }
}
