package com.kainazi.one.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
 * Assignment Q / F-56 / P2-6: OWNER vs MEMBER matrix against real controllers.
 * Authoritative policy: {@code docs/authorization-matrix.md}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RoleAuthorizationFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void ownerOnlyAdminEndpointsForbidMemberAndAllowOwner() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session owner = register("Authz Owner " + suffix, "owner-matrix-" + suffix + "@authz.test");
        Session other = register("Authz Other " + suffix, "owner-other-" + suffix + "@authz.test");
        String memberToken = createMember(owner.token(), "member-matrix-" + suffix + "@authz.test");
        String channel = createChannel(owner.token(), "Matrix Ch " + suffix);

        // Channels
        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"MYNTRA\",\"displayName\":\"Denied\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/channels/" + channel)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Denied\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/channels/" + channel + "/status")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isForbidden());

        // Marketplace credentials
        mockMvc.perform(put("/api/marketplace/connections/" + channel + "/credentials")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authType\":\"API_KEY\",\"credentialsJson\":\"{}\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/marketplace/connections/" + channel + "/authenticate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // Courier config
        mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"providerCode":"MOCK","displayName":"Denied","environment":"TEST"}
                                """))
                .andExpect(status().isForbidden());
        String courier = createCourier(owner.token(), "Ok Courier");
        mockMvc.perform(put("/api/courier-configurations/" + courier)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"Denied",
                                  "status":"ACTIVE",
                                  "environment":"TEST",
                                  "credentialsJson":"{\\"apiKey\\":\\"x\\"}"
                                }
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/courier-configurations/" + courier + "/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // Members + tenant
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"x-%s@authz.test","displayName":"X","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isForbidden());
        MvcResult peer = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"peer-%s@authz.test","displayName":"Peer","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String peerId = JsonPath.read(peer.getResponse().getContentAsString(), "$.userId");
        mockMvc.perform(patch("/api/users/" + peerId + "/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/tenants/current/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // OWNER can still perform admin writes
        mockMvc.perform(put("/api/channels/" + channel)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Renamed Matrix\"}"))
                .andExpect(status().isOk());

        // Cross-tenant remains 404 regardless of OWNER role
        mockMvc.perform(get("/api/channels/" + channel).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/users/" + peerId + "/deactivate")
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void memberCanRunDailyWarehouseOrderFulfillmentAndReturnOps() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session owner = register("Authz Ops " + suffix, "owner-ops-" + suffix + "@authz.test");
        Session other = register("Authz Ops B " + suffix, "owner-ops-b-" + suffix + "@authz.test");
        String memberToken = createMember(owner.token(), "member-ops-" + suffix + "@authz.test");
        String channel = createChannel(owner.token(), "Ops Ch " + suffix);

        String product = createProduct(memberToken, "Ops Product");
        String sku = createSku(memberToken, product, "OPS-SKU-" + suffix);
        String warehouse = createWarehouse(memberToken, "Ops WH", "OPS-" + suffix);
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":6,"reason":"seed"}
                                """.formatted(sku, warehouse)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"direction":"ADJUSTMENT_IN","reason":"count"}
                                """.formatted(sku, warehouse)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/write-off")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"referenceId":"wo-%s","reason":"damaged"}
                                """.formatted(sku, warehouse, suffix)))
                .andExpect(status().isCreated());

        String order = createOrder(memberToken, channel, sku, warehouse, 2);
        mockMvc.perform(post("/api/orders/" + order + "/confirm")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        MvcResult ff = mockMvc.perform(post("/api/orders/" + order + "/fulfillments")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String ffId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String itemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pickId + "/pick")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickId + "/complete")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + ffId + "/packages")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"OPS-BOX\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String pkgId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + pkgId + "/items")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":2}".formatted(itemId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + pkgId + "/pack")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/packages/" + pkgId + "/dispatch")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        MvcResult shipment = mockMvc.perform(get("/api/fulfillments/" + ffId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andReturn();
        String shipmentId = JsonPath.read(shipment.getResponse().getContentAsString(), "$.shipments[0].id");

        String orderItemId = JsonPath.read(
                mockMvc.perform(get("/api/orders/" + order).header("Authorization", "Bearer " + memberToken))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].id");
        mockMvc.perform(post("/api/orders/" + order + "/returns")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"fit","items":[{"orderItemId":"%s","quantity":1}]}
                                """.formatted(orderItemId)))
                .andExpect(status().isCreated());

        MvcResult exception = mockMvc.perform(post("/api/order-ops/exceptions")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":"%s","exceptionType":"FULFILLMENT_FAILED","description":"ops check"}
                                """.formatted(order)))
                .andExpect(status().isOk())
                .andReturn();
        String exceptionId = JsonPath.read(exception.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/order-ops/exceptions/" + exceptionId + "/resolve")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"ok\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        mockMvc.perform(get("/api/shipments/" + shipmentId).header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/shipments/" + shipmentId).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + other.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"reason":"x"}
                                """.formatted(sku, warehouse)))
                .andExpect(status().isNotFound());
    }

    private Session register(String company, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName":"%s",
                                  "displayName":"Owner",
                                  "email":"%s",
                                  "password":"password1"
                                }
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return new Session(JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken"));
    }

    private String createMember(String ownerToken, String email) throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","displayName":"Member","password":"password1"}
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

    private String createCourier(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "providerCode":"MOCK",
                                  "displayName":"%s",
                                  "environment":"TEST",
                                  "credentialsJson":"{\\"apiKey\\":\\"k\\"}"
                                }
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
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

    private String createOrder(String token, String channelId, String skuId, String warehouseId, int qty)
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
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private record Session(String token) {
    }
}
