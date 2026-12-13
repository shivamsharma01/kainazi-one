package com.kainazi.one.marketplace;

import static org.hamcrest.Matchers.hasSize;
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

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MarketplaceFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void importsMockOrderThroughMappingsWithIdempotencyAndTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Mkt A " + suffix, "owner-mkt-" + suffix + "@mkt.test");
        Session other = register("Mkt B " + suffix, "owner-mkt-b-" + suffix + "@mkt.test");

        mockMvc.perform(get("/api/marketplace/adapters")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/marketplace/adapters").header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.marketplaceCode=='MOCK')].integrationVersion").exists());

        String connectionId = createChannel(seller.token(), "MOCK", "Mock Acc " + suffix, "mock-" + suffix);
        mockMvc.perform(patch("/api/channels/" + connectionId + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/marketplace/connections/" + connectionId + "/credentials")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "authType":"API_KEY",
                                  "credentialsJson":"{\\"apiKey\\":\\"mock-key\\",\\"webhookSecret\\":\\"s\\"}"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialsConfigured").value(true))
                .andExpect(jsonPath("$.credentialsJson").doesNotExist());

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/authenticate")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authStatus").value("HEALTHY"));

        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "MKT-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "Delhi", "DEL-MKT-" + suffix);
        createSkuMapping(seller.token(), sku, connectionId, "EXT-SKU-1");
        createWarehouseMapping(seller.token(), warehouse, connectionId, "EXT-WH-1");

        String externalOrderId = "MOCK-ORD-" + suffix;
        MvcResult imported = mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/seed-order")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalOrderId":"%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                  },
                                  "items":[{
                                    "externalSkuId":"EXT-SKU-1",
                                    "externalWarehouseId":"EXT-WH-1",
                                    "quantity":2,
                                    "unitPrice":99.50
                                  }]
                                }
                                """.formatted(externalOrderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.orderSource").value("CHANNEL"))
                .andExpect(jsonPath("$.order.status").value("NEW"))
                .andExpect(jsonPath("$.order.externalOrderId").value(externalOrderId))
                .andExpect(jsonPath("$.order.items", hasSize(1)))
                .andExpect(jsonPath("$.sync.status").value("SUCCEEDED"))
                .andReturn();
        String orderId = JsonPath.read(imported.getResponse().getContentAsString(), "$.order.id");

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.reservations", hasSize(0)));

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/orders/import")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalOrderId\":\"%s\"}".formatted(externalOrderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.id").value(orderId));

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_CREATED",
                                  "externalEventId":"evt-%s",
                                  "externalResourceId":"%s",
                                  "sanitizedPayload":"{\\"orderId\\":\\"%s\\"}"
                                }
                                """.formatted(suffix, externalOrderId, externalOrderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.processingStatus").value("SUCCEEDED"));

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_CREATED",
                                  "externalEventId":"evt-%s",
                                  "externalResourceId":"%s"
                                }
                                """.formatted(suffix, externalOrderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.processingStatus").value("SUCCEEDED"));

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/inventory/push")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey":"inv-%s",
                                  "items":[{"externalSkuId":"EXT-SKU-1","externalWarehouseId":"EXT-WH-1","availableQuantity":5}]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));

        mockMvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void unmappedExternalSkuFailsWithoutCreatingOrder() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Mkt Map " + suffix, "owner-map-" + suffix + "@mkt.test");
        String connectionId = createChannel(seller.token(), "MOCK", "Mock Map", "map-" + suffix);
        mockMvc.perform(patch("/api/channels/" + connectionId + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/marketplace/connections/" + connectionId + "/credentials")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"authType":"API_KEY","credentialsJson":"{\\"apiKey\\":\\"x\\"}"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/seed-order")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalOrderId":"MISSING-%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                  },
                                  "items":[{
                                    "externalSkuId":"NO-MAP",
                                    "externalWarehouseId":"NO-WH",
                                    "quantity":1,
                                    "unitPrice":10
                                  }]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));

        // Failed import must leave a durable FAILED/FAILED_RETRYABLE sync row (not rolled back).
        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].status").value(org.hamcrest.Matchers.anyOf(
                        org.hamcrest.Matchers.is("FAILED"), org.hamcrest.Matchers.is("FAILED_RETRYABLE"))));
    }

    @Test
    void credentialWritesRequireOwner() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session owner = register("Own Mkt " + suffix, "owner-cred-" + suffix + "@mkt.test");
        String memberToken = addMember(owner.token(), "member-cred-" + suffix + "@mkt.test");
        String connectionId = createChannel(owner.token(), "MOCK", "Cred Acc", "cred-" + suffix);

        mockMvc.perform(put("/api/marketplace/connections/" + connectionId + "/credentials")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"authType":"API_KEY","credentialsJson":"{\\"apiKey\\":\\"x\\"}"}
                                """))
                .andExpect(status().isForbidden());
    }

    private String createSkuMapping(String token, String skuId, String connectionId, String externalSku)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/skus/" + skuId + "/mappings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalSkuId":"%s"}
                                """.formatted(connectionId, externalSku)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createWarehouseMapping(String token, String warehouseId, String connectionId, String externalWh)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalWarehouseId":"%s"}
                                """.formatted(connectionId, externalWh)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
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

    private String addMember(String ownerToken, String email) throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Member","email":"%s","password":"password1"}
                                """.formatted(email)))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"password1\"}".formatted(email)))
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
}
