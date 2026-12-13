package com.kainazi.one.shipping;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class ShippingFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void booksWithMockProviderGeneratesLabelTracksAndIsolatesTenants() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ship A " + suffix, "owner-ship-" + suffix + "@ship.test");
        Session other = register("Ship B " + suffix, "owner-ship-b-" + suffix + "@ship.test");

        mockMvc.perform(get("/api/courier-configurations")).andExpect(status().isUnauthorized());

        MvcResult config = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"Mock Test",
                                  "environment":"TEST",
                                  "credentialsJson":"{\\"apiKey\\":\\"secret-never-echo\\"}"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.providerCode").value("MOCK"))
                .andExpect(jsonPath("$.credentialsConfigured").value(true))
                .andExpect(jsonPath("$.credentialsJson").doesNotExist())
                .andReturn();
        String configId = JsonPath.read(config.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"Other Mock",
                                  "environment":"TEST"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/courier-configurations/" + configId)
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());

        DispatchedShipment dispatched = dispatchOrder(seller.token(), "Myntra Ship", "SHIP-SKU", "DEL-SHIP", 2);
        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId())
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("DISPATCHED"))
                .andExpect(jsonPath("$.bookingStatus").value("NOT_BOOKED"));

        String idem = "book-" + suffix;
        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"%s"}
                                """.formatted(configId, idem)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"))
                .andExpect(jsonPath("$.providerCode").value("MOCK"))
                .andExpect(jsonPath("$.trackingNumber", startsWith("MOCK-")))
                .andExpect(jsonPath("$.trackingEvents", hasSize(1)));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/book")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courierConfigId":"%s","idempotencyKey":"%s"}
                                """.formatted(configId, idem)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"));

        MvcResult label = mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/labels")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andReturn();
        String labelId = JsonPath.read(label.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/shipping-labels/" + labelId + "/download")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("shipping-label.pdf")));

        mockMvc.perform(get("/api/shipping-labels/" + labelId + "/download")
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/tracking/sync")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(3)));

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

        String webhookBody = """
                {
                  "tenantId":"%s",
                  "shipmentId":"%s",
                  "events":[{
                    "providerEventId":"wh-ofd-%s",
                    "providerStatus":"OFD",
                    "status":"OUT_FOR_DELIVERY",
                    "description":"Out for delivery",
                    "location":"Local hub",
                    "eventAt":"2026-04-01T10:00:00Z"
                  }]
                }
                """.formatted(seller.tenantId(), dispatched.shipmentId(), suffix);
        mockMvc.perform(post("/api/shipping/webhooks/mock")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("OUT_FOR_DELIVERY"));

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void manualBookingAndTrackingWorksWithoutCourierApi() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Manual Ship " + suffix, "owner-man-" + suffix + "@ship.test");
        DispatchedShipment dispatched = dispatchOrder(seller.token(), "Amazon Man", "MAN-SKU", "MUM-MAN", 1);

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/book-manual")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"trackingNumber":"AWB-MANUAL-1","carrierName":"Local Courier","idempotencyKey":"man-%s"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingStatus").value("BOOKED"))
                .andExpect(jsonPath("$.providerCode").value("MANUAL"))
                .andExpect(jsonPath("$.trackingNumber").value("AWB-MANUAL-1"));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/labels")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName", containsString("manual-")));

        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/tracking")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"DELIVERED","description":"Handed to customer","location":"Doorstep"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.source").value("MANUAL"));

        mockMvc.perform(get("/api/shipments/" + dispatched.shipmentId() + "/shipping")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("DELIVERED"));
    }

    @Test
    void courierConfigWritesRequireOwner() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session owner = register("Own Ship " + suffix, "owner-cfg-" + suffix + "@ship.test");
        String memberToken = addMember(owner.token(), "member-cfg-" + suffix + "@ship.test");

        mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"providerCode":"MANUAL","displayName":"Manual","environment":"TEST"}
                                """))
                .andExpect(status().isForbidden());

        MvcResult created = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"providerCode":"MANUAL","displayName":"Manual","environment":"TEST"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(put("/api/courier-configurations/" + id)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"Updated",
                                  "status":"ACTIVE",
                                  "environment":"TEST"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/courier-configurations/" + id + "/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/courier-configurations")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    private DispatchedShipment dispatchOrder(
            String token, String channelName, String skuCode, String warehouseCode, int qty) throws Exception {
        String channel = createChannel(token, channelName);
        String product = createProduct(token, "Ship Product");
        String sku = createSku(token, product, skuCode);
        String warehouse = createWarehouse(token, "WH", warehouseCode);
        receive(token, sku, warehouse, qty + 5);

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
                .andExpect(jsonPath("$.bookingStatus").value("NOT_BOOKED"))
                .andReturn();
        return new DispatchedShipment(JsonPath.read(shipment.getResponse().getContentAsString(), "$.id"));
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

    private String addMember(String ownerToken, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"Member",
                                  "email":"%s",
                                  "password":"password1"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password1"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(login.getResponse().getContentAsString(), "$.accessToken");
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

    private record DispatchedShipment(String shipmentId) {
    }
}
