package com.kainazi.one.returns;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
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
class ReturnFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void customerReturnRestocksOnlyApprovedQuantitiesAndBlocksOverReturn() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ret A " + suffix, "owner-ret-" + suffix + "@ret.test");
        Session other = register("Ret B " + suffix, "owner-ret-b-" + suffix + "@ret.test");

        mockMvc.perform(get("/api/returns")).andExpect(status().isUnauthorized());

        String channel = createChannel(seller.token(), "Myntra RET");
        String product = createProduct(seller.token(), "Hoodie");
        String sku = createSku(seller.token(), product, "RET-SKU");
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-RET");
        receive(seller.token(), sku, warehouse, 20);

        DispatchedOrder dispatched = dispatchOrder(seller.token(), channel, sku, warehouse, 5);
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(15));

        MvcResult created = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Size issue",
                                  "items":[{"orderItemId":"%s","quantity":2}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.returnType").value("CUSTOMER_RETURN"))
                .andReturn();
        String returnId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String returnItemId = JsonPath.read(created.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Too many",
                                  "items":[{"orderItemId":"%s","quantity":4}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/returns/" + returnId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/returns/" + returnId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "receivingWarehouseId":"%s",
                                  "items":[{"returnItemId":"%s","receivedQuantity":2}]
                                }
                                """.formatted(warehouse, returnItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":1,
                                    "rejectedQuantity":1,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":1,
                                    "inspectionNotes":"One good, one damaged"
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INSPECTING"))
                .andExpect(jsonPath("$.items[0].restockedQuantity").value(1));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(16));

        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":1,
                                    "rejectedQuantity":1,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":1
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/returns/" + returnId + "/complete")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.inventoryMovements.length()", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/returns/" + returnId).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void rtoRestocksWithoutApprovalAndSupportsMultipleReturns() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("RTO A " + suffix, "owner-rto-" + suffix + "@ret.test");
        String channel = createChannel(seller.token(), "Amazon RTO");
        String product = createProduct(seller.token(), "Cap");
        String sku = createSku(seller.token(), product, "RTO-SKU");
        String warehouse = createWarehouse(seller.token(), "Mumbai", "MUM-RTO");
        receive(seller.token(), sku, warehouse, 10);

        DispatchedOrder dispatched = dispatchOrder(seller.token(), channel, sku, warehouse, 4);
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(6));

        MvcResult rto = mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/rto")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Customer refused delivery","items":[{"orderItemId":"%s","quantity":2}]}
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.returnType").value("RTO"))
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"))
                .andReturn();
        String returnId = JsonPath.read(rto.getResponse().getContentAsString(), "$.id");
        String returnItemId = JsonPath.read(rto.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "receivingWarehouseId":"%s",
                                  "items":[{"returnItemId":"%s","receivedQuantity":2}]
                                }
                                """.formatted(warehouse, returnItemId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":2,
                                    "rejectedQuantity":0,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":2
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].restockedQuantity").value(2));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(8));

        mockMvc.perform(post("/api/returns/" + returnId + "/complete")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Second return",
                                  "items":[{"orderItemId":"%s","quantity":2}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Over",
                                  "items":[{"orderItemId":"%s","quantity":1}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isConflict());
    }

    @Test
    void nonRestockDispositionDoesNotIncreaseSellableStock() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Dmg A " + suffix, "owner-dmg-" + suffix + "@ret.test");
        String channel = createChannel(seller.token(), "Flipkart DMG");
        String product = createProduct(seller.token(), "Mug");
        String sku = createSku(seller.token(), product, "DMG-SKU");
        String warehouse = createWarehouse(seller.token(), "Pune", "PUN-DMG");
        receive(seller.token(), sku, warehouse, 5);
        DispatchedOrder dispatched = dispatchOrder(seller.token(), channel, sku, warehouse, 2);

        MvcResult created = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Broken",
                                  "items":[{"orderItemId":"%s","quantity":1}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andReturn();
        String returnId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String returnItemId = JsonPath.read(created.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/returns/" + returnId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "receivingWarehouseId":"%s",
                                  "items":[{"returnItemId":"%s","receivedQuantity":1}]
                                }
                                """.formatted(warehouse, returnItemId)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":0,
                                    "rejectedQuantity":1,
                                    "disposition":"DAMAGED",
                                    "restockQuantity":0
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].restockedQuantity").value(0));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(3));
    }

    private DispatchedOrder dispatchOrder(String token, String channel, String sku, String warehouse, int qty)
            throws Exception {
        String orderId = createAndConfirmOrder(token, channel, sku, warehouse, qty);
        MvcResult order = mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String orderItemId = JsonPath.read(order.getResponse().getContentAsString(), "$.items[0].id");

        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String fulfillmentItemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":%d}".formatted(qty)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-R\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentItemId":"%s","quantity":%d}
                                """.formatted(fulfillmentItemId, qty)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        MvcResult shipment = mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        String shipmentId = JsonPath.read(shipment.getResponse().getContentAsString(), "$.id");
        return new DispatchedOrder(orderId, orderItemId, shipmentId);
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

    private record DispatchedOrder(String orderId, String orderItemId, String shipmentId) {
    }
}
