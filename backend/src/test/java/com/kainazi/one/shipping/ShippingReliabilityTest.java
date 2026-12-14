package com.kainazi.one.shipping;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.shipping.provider.MockCourierProvider;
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
class ShippingReliabilityTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MockCourierProvider mockCourierProvider;

    @Autowired
    private ShippingProviderRequestRepository providerRequests;

    @Test
    void bookingFailurePersistsAndRebookCancelLabelMonotonicity() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ship Rel " + suffix, "owner-srel-" + suffix + "@ship.test");

        MvcResult failConfig = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"Fail Mock",
                                  "environment":"TEST",
                                  "credentialsJson":"{\\"apiKey\\":\\"x\\",\\"failBook\\":true}"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String failConfigId = JsonPath.read(failConfig.getResponse().getContentAsString(), "$.id");

        MvcResult okConfig = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"Ok Mock",
                                  "environment":"PRODUCTION",
                                  "credentialsJson":"{\\"apiKey\\":\\"y\\"}"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String okConfigId = JsonPath.read(okConfig.getResponse().getContentAsString(), "$.id");

        DispatchedShipment dispatched = dispatchOrder(seller.token(), "Myntra Rel " + suffix, "REL-SKU-" + suffix, "DEL-REL-" + suffix, 1);

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"fail-%s"}
                                """.formatted(failConfigId, suffix)))
                .andExpect(status().isBadGateway());

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.bookingStatus").value("FAILED"))
                .andExpect(jsonPath("$.bookingError").exists());

        mockMvc.perform(get("/api/order-ops/exceptions?status=OPEN&type=FULFILLMENT_FAILED")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"ok-%s"}
                                """.formatted(okConfigId, suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"));

        MvcResult label1 = mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/labels")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andReturn();
        String labelId1 = JsonPath.read(label1.getResponse().getContentAsString(), "$.id");

        MvcResult label2 = mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/labels")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andReturn();
        String labelId2 = JsonPath.read(label2.getResponse().getContentAsString(), "$.id");
        org.assertj.core.api.Assertions.assertThat(labelId2).isEqualTo(labelId1);

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/tracking")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"IN_TRANSIT","description":"Moving","eventAt":"2026-04-02T12:00:00Z"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/tracking")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"BOOKED","description":"Stale","eventAt":"2026-04-01T08:00:00Z"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));
        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/tracking")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(3)));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/tracking")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DELIVERED","description":"Done"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/cancel-booking")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isConflict());

        DispatchedShipment second = dispatchOrder(
                seller.token(), "Myntra Rel2 " + suffix, "REL-SKU2-" + suffix, "DEL-REL2-" + suffix, 1);
        mockMvc.perform(post("/api/shipments/" + second.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"sec-%s"}
                                """.formatted(okConfigId, suffix)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/shipments/" + second.shipmentId() + "/cancel-booking")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("CANCELLED"));

        mockMvc.perform(post("/api/shipping/webhooks/mock")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tenantId":"%s",
                                  "shipmentId":"%s",
                                  "events":[{
                                    "providerEventId":"stale-%s",
                                    "providerStatus":"BOOKED",
                                    "status":"BOOKED",
                                    "description":"stale",
                                    "eventAt":"2026-04-01T09:00:00Z"
                                  }]
                                }
                                """.formatted(seller.tenantId(), second.shipmentId(), suffix)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/shipments/" + second.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.bookingStatus").value("CANCELLED"));

        mockMvc.perform(post("/api/shipments/" + second.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"rebook-%s"}
                                """.formatted(okConfigId, suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"));
    }

    @Test
    void cancelLabelAndTrackingFailuresPersistOutsideDatabaseTransaction() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ship Fail " + suffix, "owner-sfail-" + suffix + "@ship.test");

        MvcResult failOps = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"Fail Ops Mock",
                                  "environment":"TEST",
                                  "credentialsJson":"{\\"apiKey\\":\\"z\\",\\"failCancel\\":true,\\"failLabel\\":true,\\"failTrack\\":true}"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String failOpsId = JsonPath.read(failOps.getResponse().getContentAsString(), "$.id");

        DispatchedShipment dispatched =
                dispatchOrder(seller.token(), "Myntra Fail " + suffix, "FAIL-SKU-" + suffix, "DEL-FAIL-" + suffix, 1);

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"book-%s"}
                                """.formatted(failOpsId, suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"));
        org.assertj.core.api.Assertions.assertThat(mockCourierProvider.lastCallHeldDatabaseTransaction()).isFalse();

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/cancel-booking")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isBadGateway());
        org.assertj.core.api.Assertions.assertThat(mockCourierProvider.lastCallHeldDatabaseTransaction()).isFalse();

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"))
                .andExpect(jsonPath("$.bookingError").value("Mock courier refused cancellation"));

        java.util.List<ShippingProviderRequest> cancelRows = providerRequests.findByTenantIdAndShipmentIdOrderByCreatedAtDesc(
                UUID.fromString(seller.tenantId()), UUID.fromString(dispatched.shipmentId()));
        org.assertj.core.api.Assertions.assertThat(cancelRows)
                .anyMatch(row -> row.getOperation() == ShippingOperation.CANCEL && !row.isSuccess());

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/labels")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isBadGateway());
        org.assertj.core.api.Assertions.assertThat(mockCourierProvider.lastCallHeldDatabaseTransaction()).isFalse();
        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/labels")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/tracking/sync")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isBadGateway());
        org.assertj.core.api.Assertions.assertThat(mockCourierProvider.lastCallHeldDatabaseTransaction()).isFalse();

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"))
                .andExpect(jsonPath("$.bookingError").value("Mock courier tracking unavailable"));
    }

    private DispatchedShipment dispatchOrder(
            String token, String channelName, String skuCode, String warehouseCode, int qty) throws Exception {
        MvcResult channel = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"%s"}
                                """.formatted(channelName)))
                .andExpect(status().isCreated())
                .andReturn();
        String channelId = JsonPath.read(channel.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + channelId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        MvcResult product = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ship Product\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String productId = JsonPath.read(product.getResponse().getContentAsString(), "$.id");
        MvcResult sku = mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerSkuCode\":\"%s\"}".formatted(skuCode)))
                .andExpect(status().isCreated())
                .andReturn();
        String skuId = JsonPath.read(sku.getResponse().getContentAsString(), "$.id");
        MvcResult wh = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"WH","code":"%s","addressLine1":"12 Industrial Road",
                                  "city":"New Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                }
                                """.formatted(warehouseCode)))
                .andExpect(status().isCreated())
                .andReturn();
        String warehouseId = JsonPath.read(wh.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(skuId, warehouseId, qty + 5)))
                .andExpect(status().isCreated());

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
                                """.formatted(channelId, skuId, warehouseId, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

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
                        .content("{\"packageReference\":\"BOX-S\"}"))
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
        return new DispatchedShipment(JsonPath.read(shipment.getResponse().getContentAsString(), "$.id"));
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
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                JsonPath.read(body, "$.user.tenantId").toString());
    }

    private record Session(String token, String tenantId) {}

    private record DispatchedShipment(String shipmentId) {}
}
