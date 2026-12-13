package com.kainazi.one.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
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
 * Assignment N: synthetic seller operating day against disposable MySQL 8.4 (MOCK marketplace and
 * MOCK courier only). Passing proves the OMS API contract and invariants for this script; it does
 * not prove acceptance by a real Myntra account, courier, or seller. See
 * {@code docs/seller-workflow-validation.md}. Tag Loop workbook lifecycle is intentionally left to
 * {@code TagLoopLifecycleIntegrityFlowTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SellerWorkflowValidationTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void sellerDayKeepsOrdersInventoryShipmentsAndReturnsConsistent() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session owner = register("Seller Day " + suffix, "owner-day-" + suffix + "@seller.test");
        Session other = register("Other Seller " + suffix, "owner-other-" + suffix + "@seller.test");
        String memberToken = createMember(owner.token(), "member-day-" + suffix + "@seller.test");

        mockMvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());

        // ---- A. Setup: channels, warehouses, catalog, mappings, opening stock ----
        String channel = activateMock(
                owner.token(), "Day Mock " + suffix, "day-" + suffix, "{\"apiKey\":\"day-key\",\"webhookSecret\":\"s\"}");
        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/authenticate")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authStatus").value("HEALTHY"));
        String failingChannel = activateMock(
                owner.token(), "Failing Mock " + suffix, "fail-" + suffix, "{\"apiKey\":\"k\",\"failInventory\":true}");

        String whNorth = createWarehouse(owner.token(), "North DC", "N-" + suffix);
        String whSouth = createWarehouse(owner.token(), "South DC", "S-" + suffix);
        String tee = createProduct(owner.token(), "Black Tee");
        String jeans = createProduct(owner.token(), "Blue Jeans");
        String teeM = createSku(owner.token(), tee, "TEE-M-" + suffix);
        String teeL = createSku(owner.token(), tee, "TEE-L-" + suffix);
        String jeans32 = createSku(owner.token(), jeans, "JEANS-32-" + suffix);

        createSkuMapping(owner.token(), teeM, channel, "EXT-TEE-M");
        createSkuMapping(owner.token(), jeans32, channel, "EXT-JEANS-32");
        createWarehouseMapping(owner.token(), whNorth, channel, "EXT-WH-N");
        createWarehouseMapping(owner.token(), whSouth, channel, "EXT-WH-S");

        // MEMBER performs day-to-day stock receipt (not OWNER-only).
        receive(memberToken, teeM, whNorth, 20);
        receive(memberToken, teeM, whSouth, 5);
        receive(memberToken, teeL, whNorth, 15);
        receive(memberToken, jeans32, whSouth, 12);
        assertBalance(owner.token(), teeM, whNorth, 20, 0);
        assertBalance(owner.token(), teeM, whSouth, 5, 0);
        assertBalance(owner.token(), teeL, whNorth, 15, 0);
        assertBalance(owner.token(), jeans32, whSouth, 12, 0);

        // ---- B. Marketplace intake: multi-line, two-warehouse order + idempotent re-import + unmapped failure ----
        String externalOrderId = "DAY-ORD-" + suffix;
        MvcResult seeded = mockMvc.perform(post("/api/marketplace/connections/" + channel + "/mock/seed-order")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalOrderId":"%s",
                                  "customerName":"Buyer Day",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                  },
                                  "items":[
                                    {"externalSkuId":"EXT-TEE-M","externalWarehouseId":"EXT-WH-N","quantity":3,"unitPrice":499.00},
                                    {"externalSkuId":"EXT-JEANS-32","externalWarehouseId":"EXT-WH-S","quantity":2,"unitPrice":1299.00}
                                  ]
                                }
                                """.formatted(externalOrderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sync.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.order.status").value("NEW"))
                .andExpect(jsonPath("$.order.orderSource").value("CHANNEL"))
                .andExpect(jsonPath("$.order.items", hasSize(2)))
                .andExpect(jsonPath("$.order.reservations", hasSize(0)))
                .andReturn();
        String importedOrder = JsonPath.read(seeded.getResponse().getContentAsString(), "$.order.id");

        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/orders/import")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalOrderId\":\"%s\"}".formatted(externalOrderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.id").value(importedOrder));
        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/mock/seed-order")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalOrderId":"UNMAPPED-%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                  },
                                  "items":[{"externalSkuId":"NO-MAP","externalWarehouseId":"NO-WH","quantity":1,"unitPrice":10}]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        // ---- C. Manual orders: confirm/reserve, insufficient stock, hold/reopen, cancel ----
        String orderTwo = createOrder(
                memberToken, channel, new Line(teeL, whNorth, 2, "799.00"), new Line(teeM, whNorth, 1, "499.00"));
        String orderThree = createOrder(
                owner.token(), channel, new Line(jeans32, whSouth, 1, "1299.00"), new Line(teeM, whSouth, 2, "499.00"));
        String holdOrder = createOrder(memberToken, channel, new Line(teeL, whNorth, 1, "799.00"));
        String bigOrder = createOrder(memberToken, channel, new Line(teeL, whNorth, 99, "799.00"));

        confirm(owner.token(), importedOrder, 2);
        confirm(memberToken, orderTwo, 2);
        confirm(owner.token(), orderThree, 2);
        assertBalance(owner.token(), teeM, whNorth, 20, 4);
        assertBalance(owner.token(), teeM, whSouth, 5, 2);
        assertBalance(owner.token(), teeL, whNorth, 15, 2);
        assertBalance(owner.token(), jeans32, whSouth, 12, 3);
        assertInventoryIntegrity(owner.tenantId());

        mockMvc.perform(post("/api/orders/" + importedOrder + "/confirm")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/orders/" + bigOrder + "/confirm")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/orders/" + bigOrder).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.reservations", hasSize(0)));
        assertBalance(owner.token(), teeL, whNorth, 15, 2);
        cancel(owner.token(), bigOrder, "Customer abandoned oversized order");

        // Hold is only legal before confirm; reopen returns to NEW; confirm then reserves.
        mockMvc.perform(post("/api/orders/" + orderTwo + "/hold")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"too late\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/orders/" + holdOrder + "/hold")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Address verification\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_HOLD"));
        assertBalance(owner.token(), teeL, whNorth, 15, 2);
        mockMvc.perform(post("/api/orders/" + holdOrder + "/reopen")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEW"));
        confirm(owner.token(), holdOrder, 1);
        assertBalance(owner.token(), teeL, whNorth, 15, 3);
        cancel(owner.token(), holdOrder, "Customer cancelled after address check");
        assertBalance(owner.token(), teeL, whNorth, 15, 2);
        mockMvc.perform(get("/api/orders/" + holdOrder).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.reservations", hasSize(0)));
        assertInventoryIntegrity(owner.tenantId());

        // ---- D. Fulfillment of imported order: two warehouses, short pick, three packages ----
        MvcResult ff1 = mockMvc.perform(post("/api/orders/" + importedOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.pickTasks", hasSize(2)))
                .andReturn();
        String ff1Body = ff1.getResponse().getContentAsString();
        String fulfillment1 = JsonPath.read(ff1Body, "$.id");
        mockMvc.perform(get("/api/orders/" + importedOrder).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        // Tee fully picked from North; jeans short-picked 1 of 2 from South.
        pick(memberToken, firstString(ff1Body, "$.pickTasks[?(@.skuId=='" + teeM + "')].id"), 3, "COMPLETED");
        pick(memberToken, firstString(ff1Body, "$.pickTasks[?(@.skuId=='" + jeans32 + "')].id"), 1, "SHORT");
        mockMvc.perform(get("/api/fulfillments/" + fulfillment1).header("Authorization", "Bearer " + memberToken))
                .andExpect(jsonPath("$.status").value("PICKED"));

        String teeFfItem = firstString(ff1Body, "$.items[?(@.skuId=='" + teeM + "')].id");
        String jeansFfItem = firstString(ff1Body, "$.items[?(@.skuId=='" + jeans32 + "')].id");

        String box1 = createPackage(memberToken, fulfillment1, "BOX-1-" + suffix);
        mockMvc.perform(post("/api/packages/" + box1 + "/items")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":4}".formatted(teeFfItem)))
                .andExpect(status().isConflict());
        addPackageItem(memberToken, box1, teeFfItem, 2);
        String shipment1a = packAndDispatch(memberToken, box1);
        mockMvc.perform(get("/api/orders/" + importedOrder).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("PARTIALLY_FULFILLED"));
        assertBalance(owner.token(), teeM, whNorth, 18, 2);

        String box2 = createPackage(memberToken, fulfillment1, "BOX-2-" + suffix);
        addPackageItem(memberToken, box2, teeFfItem, 1);
        packAndDispatch(memberToken, box2);
        String box3 = createPackage(memberToken, fulfillment1, "BOX-3-" + suffix);
        addPackageItem(memberToken, box3, jeansFfItem, 1);
        packAndDispatch(memberToken, box3);
        assertBalance(owner.token(), teeM, whNorth, 17, 1);
        // Short-pick released this order's unpicked jean; orderThree still holds 1 reserved on the same SKU.
        assertBalance(owner.token(), jeans32, whSouth, 11, 1);

        mockMvc.perform(get("/api/fulfillments/" + fulfillment1).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.shipments", hasSize(3)))
                .andExpect(jsonPath("$.packages", hasSize(3)));
        // F-04: residual wave for the short-picked jean.
        MvcResult ffResidual = mockMvc.perform(post("/api/orders/" + importedOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andReturn();
        String residualBody = ffResidual.getResponse().getContentAsString();
        String residualFf = JsonPath.read(residualBody, "$.id");
        pick(memberToken, JsonPath.read(residualBody, "$.pickTasks[0].id"), 1, "COMPLETED");
        String residualItem = JsonPath.read(residualBody, "$.items[0].id");
        String residualBox = createPackage(memberToken, residualFf, "BOX-JEANS-RESID-" + suffix);
        addPackageItem(memberToken, residualBox, residualItem, 1);
        packAndDispatch(memberToken, residualBox);
        mockMvc.perform(get("/api/orders/" + importedOrder).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("FULFILLED"));
        // orderThree still reserves 1 jean until D3.
        assertBalance(owner.token(), jeans32, whSouth, 10, 1);
        assertInventoryIntegrity(owner.tenantId());

        // ---- D2/D3. Remaining orders: full pick, single package each (North and South) ----
        String shipment2 = fulfillFully(memberToken, orderTwo, "BOX-ORDER2-" + suffix);
        assertBalance(owner.token(), teeL, whNorth, 13, 0);
        assertBalance(owner.token(), teeM, whNorth, 16, 0);
        String shipment3 = fulfillFully(memberToken, orderThree, "BOX-ORDER3-" + suffix);
        assertBalance(owner.token(), jeans32, whSouth, 9, 0);
        assertBalance(owner.token(), teeM, whSouth, 3, 0);
        mockMvc.perform(get("/api/orders/" + orderTwo).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("FULFILLED"));
        mockMvc.perform(get("/api/orders/" + orderThree).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("FULFILLED"));
        assertInventoryIntegrity(owner.tenantId());

        // ---- E. Shipping: booking failure, recovery, delivered shipment ----
        String failCourier = createCourier(owner.token(), "Fail Book", "TEST", "{\"apiKey\":\"x\",\"failBook\":true}");
        String okCourier = createCourier(owner.token(), "Ok Book", "PRODUCTION", "{\"apiKey\":\"y\"}");

        mockMvc.perform(post("/api/shipments/" + shipment3 + "/book")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courierConfigId\":\"%s\",\"idempotencyKey\":\"fail-%s\"}".formatted(failCourier, suffix)))
                .andExpect(status().isBadGateway());
        mockMvc.perform(get("/api/shipments/" + shipment3 + "/shipping")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(jsonPath("$.bookingStatus").value("FAILED"))
                .andExpect(jsonPath("$.bookingError").exists());
        MvcResult bookingExceptions = mockMvc.perform(get("/api/order-ops/exceptions?status=OPEN&type=FULFILLMENT_FAILED")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andReturn();
        String bookingExceptionId = JsonPath.read(bookingExceptions.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/shipments/" + shipment3 + "/book")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courierConfigId\":\"%s\",\"idempotencyKey\":\"ok-%s\"}".formatted(okCourier, suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"));
        mockMvc.perform(post("/api/order-ops/exceptions/" + bookingExceptionId + "/resolve")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Rebooked with working courier\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mockMvc.perform(post("/api/shipments/" + shipment2 + "/book")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courierConfigId\":\"%s\",\"idempotencyKey\":\"ok2-%s\"}".formatted(okCourier, suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"));
        mockMvc.perform(post("/api/shipments/" + shipment2 + "/labels")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        trackingEvent(memberToken, shipment2, "IN_TRANSIT");
        trackingEvent(memberToken, shipment2, "DELIVERED");
        mockMvc.perform(get("/api/shipments/" + shipment2 + "/shipping")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        // Shipment 1a was dispatched but never booked: still a valid dispatched shipment.
        mockMvc.perform(get("/api/shipments/" + shipment1a).header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        // ---- F. Marketplace sync: success on healthy connection, durable failure on failing connection ----
        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/inventory/push")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey":"inv-ok-%s",
                                  "items":[{"externalSkuId":"EXT-TEE-M","externalWarehouseId":"EXT-WH-N","availableQuantity":16}]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/fulfillment/push")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalOrderId":"%s","status":"SHIPPED","carrierName":"Mock","idempotencyKey":"ff-ok-%s"}
                                """.formatted(externalOrderId, suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        mockMvc.perform(post("/api/marketplace/connections/" + failingChannel + "/inventory/push")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey":"inv-fail-%s",
                                  "items":[{"externalSkuId":"EXT-TEE-M","externalWarehouseId":"EXT-WH-N","availableQuantity":1}]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isBadGateway());
        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + failingChannel)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].status").value("FAILED_RETRYABLE"))
                .andExpect(jsonPath("$.items[0].lastErrorMessage").exists());
        mockMvc.perform(get("/api/order-ops/exceptions?status=OPEN&type=MARKETPLACE_SYNC_FAILED")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", greaterThanOrEqualTo(1)));

        // ---- G. Returns: delivered RTO rejected; customer return (restock + damaged); RTO restock ----
        mockMvc.perform(post("/api/shipments/" + shipment2 + "/rto")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Buyer refused after delivery\"}"))
                .andExpect(status().isConflict());

        MvcResult order2Detail = mockMvc.perform(get("/api/orders/" + orderTwo)
                        .header("Authorization", "Bearer " + owner.token()))
                .andReturn();
        String order2Body = order2Detail.getResponse().getContentAsString();
        String teeLOrderItem = firstString(order2Body, "$.items[?(@.skuId=='" + teeL + "')].id");
        String teeMOrderItem = firstString(order2Body, "$.items[?(@.skuId=='" + teeM + "')].id");

        mockMvc.perform(get("/api/orders/" + orderTwo + "/return-eligibility")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/orders/" + orderTwo + "/returns")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Too many","items":[{"orderItemId":"%s","quantity":5}]}
                                """.formatted(teeLOrderItem)))
                .andExpect(status().isConflict());

        MvcResult customerReturn = mockMvc.perform(post("/api/orders/" + orderTwo + "/returns")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Customer return",
                                  "items":[
                                    {"orderItemId":"%s","quantity":1},
                                    {"orderItemId":"%s","quantity":1}
                                  ]
                                }
                                """.formatted(teeLOrderItem, teeMOrderItem)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.returnType").value("CUSTOMER_RETURN"))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andReturn();
        String returnBody = customerReturn.getResponse().getContentAsString();
        String returnId = JsonPath.read(returnBody, "$.id");
        String teeLReturnItem = firstString(returnBody, "$.items[?(@.skuId=='" + teeL + "')].id");
        String teeMReturnItem = firstString(returnBody, "$.items[?(@.skuId=='" + teeM + "')].id");

        returnStep(owner.token(), returnId, "approve");
        returnStep(owner.token(), returnId, "mark-in-transit");
        // Returns hub is South, even though the sale shipped from North.
        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "receivingWarehouseId":"%s",
                                  "items":[
                                    {"returnItemId":"%s","receivedQuantity":1},
                                    {"returnItemId":"%s","receivedQuantity":1}
                                  ]
                                }
                                """.formatted(whSouth, teeLReturnItem, teeMReturnItem)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[
                                    {"returnItemId":"%s","acceptedQuantity":1,"rejectedQuantity":0,
                                     "disposition":"RESTOCK","restockQuantity":1},
                                    {"returnItemId":"%s","acceptedQuantity":0,"rejectedQuantity":1,
                                     "disposition":"DAMAGED","restockQuantity":0}
                                  ]
                                }
                                """.formatted(teeLReturnItem, teeMReturnItem)))
                .andExpect(status().isOk());
        returnStep(owner.token(), returnId, "complete");
        mockMvc.perform(get("/api/returns/" + returnId).header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        assertBalance(owner.token(), teeL, whSouth, 1, 0);
        assertBalance(owner.token(), teeL, whNorth, 13, 0);
        assertBalance(owner.token(), teeM, whNorth, 16, 0);

        // RTO on a booked, in-transit (not delivered) shipment from order three.
        trackingEvent(memberToken, shipment3, "IN_TRANSIT");
        MvcResult rto = mockMvc.perform(post("/api/shipments/" + shipment3 + "/rto")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Refused at doorstep\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.returnType").value("RTO"))
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andReturn();
        String rtoBody = rto.getResponse().getContentAsString();
        String rtoId = JsonPath.read(rtoBody, "$.id");
        String jeansRtoItem = firstString(rtoBody, "$.items[?(@.skuId=='" + jeans32 + "')].id");
        String teeRtoItem = firstString(rtoBody, "$.items[?(@.skuId=='" + teeM + "')].id");
        mockMvc.perform(post("/api/shipments/" + shipment3 + "/rto")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/returns/" + rtoId + "/receive")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "receivingWarehouseId":"%s",
                                  "items":[
                                    {"returnItemId":"%s","receivedQuantity":1},
                                    {"returnItemId":"%s","receivedQuantity":2}
                                  ]
                                }
                                """.formatted(whSouth, jeansRtoItem, teeRtoItem)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + rtoId + "/inspect")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[
                                    {"returnItemId":"%s","acceptedQuantity":1,"rejectedQuantity":0,
                                     "disposition":"RESTOCK","restockQuantity":1},
                                    {"returnItemId":"%s","acceptedQuantity":1,"rejectedQuantity":1,
                                     "disposition":"RESTOCK","restockQuantity":1}
                                  ]
                                }
                                """.formatted(jeansRtoItem, teeRtoItem)))
                .andExpect(status().isOk());
        returnStep(owner.token(), rtoId, "complete");
        // Imported order dispatched both jeans (short-pick + residual); orderThree RTO restocks 1 → 10.
        assertBalance(owner.token(), jeans32, whSouth, 10, 0);
        assertBalance(owner.token(), teeM, whSouth, 4, 0);
        mockMvc.perform(get("/api/inventory/movements?movementType=RTO_RESTOCK")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.items", hasSize(2)));
        mockMvc.perform(get("/api/inventory/movements?movementType=CUSTOMER_RETURN")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        // ---- Final reconciliation ----
        assertInventoryIntegrity(owner.tenantId());
        // bigOrder + holdOrder cancelled; imported + orderTwo + orderThree fulfilled (incl. residual wave).
        mockMvc.perform(get("/api/orders?status=CANCELLED").header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.totalItems").value(2));
        mockMvc.perform(get("/api/orders?status=FULFILLED").header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.totalItems").value(3));
        mockMvc.perform(get("/api/returns").header("Authorization", "Bearer " + owner.token()))
                .andExpect(jsonPath("$.totalItems").value(2));
        mockMvc.perform(get("/api/order-ops/work-queues").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk());

        // ---- Tenant isolation: every scenario object is invisible to a second seller ----
        for (String path : List.of(
                "/api/orders/" + importedOrder,
                "/api/orders/" + orderTwo + "/history",
                "/api/fulfillments/" + fulfillment1,
                "/api/shipments/" + shipment3,
                "/api/shipments/" + shipment3 + "/shipping",
                "/api/returns/" + returnId,
                "/api/returns/" + rtoId,
                "/api/channels/" + channel,
                "/api/courier-configurations/" + okCourier)) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + other.token()))
                    .andExpect(status().isNotFound());
        }
        for (String path : List.of(
                "/api/orders", "/api/inventory/balances", "/api/returns", "/api/shipments", "/api/fulfillments")) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + other.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items", hasSize(0)));
        }
        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + failingChannel)
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(jsonPath("$.items", hasSize(0)));
        String otherChannel = activateMock(other.token(), "Other Mock", "other-" + suffix, "{\"apiKey\":\"o\"}");
        String otherCourier = createCourier(other.token(), "Other Ok", "PRODUCTION", "{\"apiKey\":\"o\"}");
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channel, new Line(teeM, whNorth, 1, "10"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(otherChannel, new Line(teeM, whNorth, 1, "10"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/shipments/" + shipment3 + "/book")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courierConfigId\":\"%s\"}".formatted(otherCourier)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders/" + orderTwo + "/returns")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"x","items":[{"orderItemId":"%s","quantity":1}]}
                                """.formatted(teeLOrderItem)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skuId\":\"%s\",\"warehouseId\":\"%s\",\"quantity\":1}".formatted(teeM, whNorth)))
                .andExpect(status().isNotFound());
        assertInventoryIntegrity(owner.tenantId());
    }

    @Test
    void ownerOnlyOperationsRejectMemberWhileDailyOperationsStayOpenToMember() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session owner = register("Roles " + suffix, "owner-roles-" + suffix + "@seller.test");
        String memberToken = createMember(owner.token(), "member-roles-" + suffix + "@seller.test");
        String channel = activateMock(owner.token(), "Roles Mock " + suffix, "roles-" + suffix, "{\"apiKey\":\"k\"}");

        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEMBER"));

        // OWNER-only (@PreAuthorize("hasRole('OWNER')"))
        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"MYNTRA\",\"displayName\":\"Denied\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/channels/" + channel + "/status")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/channels/" + channel)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Renamed\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/marketplace/connections/" + channel + "/credentials")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authType\":\"API_KEY\",\"credentialsJson\":\"{}\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/authenticate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"providerCode":"MOCK","displayName":"Denied","environment":"TEST"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"x-%s@seller.test","displayName":"X","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/tenants/current/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
        MvcResult peer = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"peer-%s@seller.test","displayName":"Peer","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String peerId = JsonPath.read(peer.getResponse().getContentAsString(), "$.userId");
        mockMvc.perform(patch("/api/users/" + peerId + "/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // Same endpoints work for OWNER (guards the 403s above against a broken fixture).
        String courier = createCourier(owner.token(), "Owner Mock", "TEST", "{\"apiKey\":\"o\"}");

        // MEMBER day-to-day: read config, catalog, stock, orders, fulfill, exceptions, marketplace sync.
        mockMvc.perform(get("/api/channels/" + channel).header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/courier-configurations/" + courier).header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        String product = createProduct(memberToken, "Member Product");
        String sku = createSku(memberToken, product, "ROLE-SKU-" + suffix);
        String warehouse = createWarehouse(memberToken, "Role WH", "R-" + suffix);
        receive(memberToken, sku, warehouse, 8);
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"direction":"ADJUSTMENT_IN","reason":"cycle count"}
                                """.formatted(sku, warehouse)))
                .andExpect(status().isCreated());
        String order = createOrder(memberToken, channel, new Line(sku, warehouse, 2, "10.00"));
        confirm(memberToken, order, 1);
        mockMvc.perform(post("/api/orders/" + order + "/cancel")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Member cancel ok\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        String fulfillOrder = createOrder(memberToken, channel, new Line(sku, warehouse, 1, "10.00"));
        confirm(memberToken, fulfillOrder, 1);
        MvcResult ff = mockMvc.perform(post("/api/orders/" + fulfillOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String ffItemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");
        String ffId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        pick(memberToken, pickTaskId, 1, "COMPLETED");
        String box = createPackage(memberToken, ffId, "ROLE-BOX-" + suffix);
        addPackageItem(memberToken, box, ffItemId, 1);
        packAndDispatch(memberToken, box);
        MvcResult exception = mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","exceptionType":"FULFILLMENT_FAILED","description":"role check"}
                                """.formatted(fulfillOrder)))
                .andExpect(status().isOk())
                .andReturn();
        String exceptionId = JsonPath.read(exception.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/order-ops/exceptions/" + exceptionId + "/resolve")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"resolved by member\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/inventory/push")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idempotencyKey":"role-%s","items":[{"externalSkuId":"E","externalWarehouseId":"W","availableQuantity":1}]}
                                """.formatted(suffix)))
                .andExpect(status().isOk());
        assertInventoryIntegrity(owner.tenantId());
    }

    // ---- diagnostics ----

    /** Read-only invariants; every violation count must be zero for the tenant. */
    private void assertInventoryIntegrity(String tenantId) {
        Integer balances =
                jdbc.queryForObject("SELECT COUNT(*) FROM inventory_balances WHERE tenant_id = ?", Integer.class, tenantId);
        assertThat(balances).isPositive();

        Integer outOfRange = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM inventory_balances
                WHERE tenant_id = ?
                  AND (on_hand_quantity < 0 OR reserved_quantity < 0 OR reserved_quantity > on_hand_quantity)
                """,
                Integer.class,
                tenantId);
        assertThat(outOfRange).as("balances with negative or over-reserved quantities").isZero();

        Integer reservedDrift = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM inventory_balances b
                WHERE b.tenant_id = ?
                  AND b.reserved_quantity <> COALESCE((
                        SELECT SUM(r.quantity) FROM inventory_reservations r
                        WHERE r.balance_id = b.id AND r.status = 'ACTIVE'), 0)
                """,
                Integer.class,
                tenantId);
        assertThat(reservedDrift).as("balances where reserved != SUM(ACTIVE reservations)").isZero();

        Integer ledgerDrift = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM inventory_balances b
                WHERE b.tenant_id = ?
                  AND (b.on_hand_quantity <> COALESCE((
                            SELECT SUM(m.on_hand_after - m.on_hand_before) FROM inventory_movements m
                            WHERE m.balance_id = b.id), 0)
                    OR b.reserved_quantity <> COALESCE((
                            SELECT SUM(m.reserved_after - m.reserved_before) FROM inventory_movements m
                            WHERE m.balance_id = b.id), 0))
                """,
                Integer.class,
                tenantId);
        assertThat(ledgerDrift).as("balances that do not equal the sum of their movement ledger").isZero();
    }

    private void assertBalance(String token, String skuId, String warehouseId, int onHand, int reserved)
            throws Exception {
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId + "&warehouseId=" + warehouseId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(onHand))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(reserved))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(onHand - reserved));
    }

    // ---- scenario helpers ----

    private void confirm(String token, String orderId, int expectedReservations) throws Exception {
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.reservations", hasSize(expectedReservations)));
    }

    private void cancel(String token, String orderId, String reason) throws Exception {
        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"%s\"}".formatted(reason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    private void pick(String token, String pickTaskId, int quantity, String expectedTaskStatus) throws Exception {
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":%d}".formatted(quantity)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pickedQuantity").value(quantity));
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(expectedTaskStatus));
    }

    private String createPackage(String token, String fulfillmentId, String reference) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"%s\",\"weightKg\":1.2}".formatted(reference)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void addPackageItem(String token, String packageId, String fulfillmentItemId, int quantity)
            throws Exception {
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":%d}".formatted(fulfillmentItemId, quantity)))
                .andExpect(status().isCreated());
    }

    /** Packs and dispatches an already-filled package; returns the shipment id. */
    private String packAndDispatch(String token, String packageId) throws Exception {
        mockMvc.perform(post("/api/packages/" + packageId + "/pack").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKED"));
        MvcResult shipment = mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"))
                .andReturn();
        return JsonPath.read(shipment.getResponse().getContentAsString(), "$.id");
    }

    /** Full pick of every line, one package containing all lines, dispatch. Returns the shipment id. */
    private String fulfillFully(String token, String orderId, String packageReference) throws Exception {
        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = ff.getResponse().getContentAsString();
        String fulfillmentId = JsonPath.read(body, "$.id");
        int tasks = JsonPath.read(body, "$.pickTasks.length()");
        for (int i = 0; i < tasks; i++) {
            pick(
                    token,
                    JsonPath.read(body, "$.pickTasks[" + i + "].id"),
                    JsonPath.read(body, "$.pickTasks[" + i + "].requestedQuantity"),
                    "COMPLETED");
        }
        String packageId = createPackage(token, fulfillmentId, packageReference);
        int items = JsonPath.read(body, "$.items.length()");
        for (int i = 0; i < items; i++) {
            addPackageItem(
                    token,
                    packageId,
                    JsonPath.read(body, "$.items[" + i + "].id"),
                    JsonPath.read(body, "$.items[" + i + "].requestedQuantity"));
        }
        return packAndDispatch(token, packageId);
    }

    private void trackingEvent(String token, String shipmentId, String statusValue) throws Exception {
        mockMvc.perform(post("/api/shipments/" + shipmentId + "/tracking")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"%s\",\"description\":\"%s\"}".formatted(statusValue, statusValue)))
                .andExpect(status().isOk());
    }

    private void returnStep(String token, String returnId, String action) throws Exception {
        mockMvc.perform(post("/api/returns/" + returnId + "/" + action)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    private String createCourier(String token, String name, String environment, String credentialsJson)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"%s",
                                  "environment":"%s",
                                  "credentialsJson":%s
                                }
                                """.formatted(name, environment, quoteJson(credentialsJson))))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createOrder(String token, String channelId, Line... lines) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson(channelId, lines)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.orderSource").value("MANUAL"))
                .andExpect(jsonPath("$.items", hasSize(lines.length)))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String orderJson(String channelId, Line... lines) {
        String items = java.util.Arrays.stream(lines)
                .map(line -> """
                        {"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":%s,"discount":0,"tax":0}"""
                        .formatted(line.skuId(), line.warehouseId(), line.quantity(), line.unitPrice()))
                .collect(Collectors.joining(","));
        return """
                {
                  "channelConnectionId":"%s",
                  "customerName":"Buyer",
                  "shippingAddress":{
                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                  },
                  "currency":"INR",
                  "items":[%s]
                }
                """.formatted(channelId, items);
    }

    private static String firstString(String json, String path) {
        List<String> values = JsonPath.read(json, path);
        assertThat(values).as(path).isNotEmpty();
        return values.get(0);
    }

    // ---- setup helpers (same shape as OrderFlowTest / MarketplaceFlowTest) ----

    private String activateMock(String token, String name, String externalId, String credentialsJson)
            throws Exception {
        String connectionId = createChannel(token, "MOCK", name, externalId);
        mockMvc.perform(patch("/api/channels/" + connectionId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/marketplace/connections/" + connectionId + "/credentials")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"authType":"API_KEY","credentialsJson":%s}
                                """.formatted(quoteJson(credentialsJson))))
                .andExpect(status().isOk());
        return connectionId;
    }

    private static String quoteJson(String raw) {
        return "\"" + raw.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private void createSkuMapping(String token, String skuId, String connectionId, String externalSkuId)
            throws Exception {
        mockMvc.perform(post("/api/skus/" + skuId + "/mappings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalSkuId":"%s"}
                                """.formatted(connectionId, externalSkuId)))
                .andExpect(status().isCreated());
    }

    private void createWarehouseMapping(String token, String warehouseId, String connectionId, String externalId)
            throws Exception {
        mockMvc.perform(post("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalWarehouseId":"%s"}
                                """.formatted(connectionId, externalId)))
                .andExpect(status().isCreated());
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

    private String createChannel(String token, String type, String name, String externalId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"%s","displayName":"%s","externalAccountId":"%s"}
                                """.formatted(type, name, externalId)))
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
                                  "name":"%s","code":"%s","addressLine1":"12 Industrial Road",
                                  "city":"New Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createMember(String ownerToken, String email) throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","displayName":"Warehouse Member","password":"password1"}
                                """.formatted(email)))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password1"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(login.getResponse().getContentAsString(), "$.accessToken");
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
        String body = result.getResponse().getContentAsString();
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                JsonPath.read(body, "$.user.tenantId").toString());
    }

    private record Session(String token, String tenantId) {}

    private record Line(String skuId, String warehouseId, int quantity, String unitPrice) {}
}
