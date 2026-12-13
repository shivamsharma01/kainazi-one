package com.kainazi.one.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class InventoryFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesInventoryBalancesReservationsAndTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session sellerA = register("Inventory A " + suffix, "owner-a-" + suffix + "@inventory.test");
        Session sellerB = register("Inventory B " + suffix, "owner-b-" + suffix + "@inventory.test");

        mockMvc.perform(get("/api/inventory/balances")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/inventory/receive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isUnauthorized());

        String productId = createProduct(sellerA.token(), "Black Tee");
        String skuId = createSku(sellerA.token(), productId, "INV-SKU-M");
        String warehouseId = createWarehouse(sellerA.token(), "Delhi Main", "DEL-INV");
        String otherSku = createSku(sellerB.token(), createProduct(sellerB.token(), "Other Tee"), "INV-SKU-M");
        String otherWarehouse = createWarehouse(sellerB.token(), "Other WH", "DEL-INV");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-a-%s@inventory.test",
                                  "displayName": "Member A",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());
        String memberToken = login("member-a-" + suffix + "@inventory.test", "password1");

        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":20,"reason":"Initial stock"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.onHandQuantity").value(20))
                .andExpect(jsonPath("$.reservedQuantity").value(0))
                .andExpect(jsonPath("$.availableQuantity").value(20))
                .andExpect(jsonPath("$.sellerSkuCode").value("INV-SKU-M"));

        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":5}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.onHandQuantity").value(25));

        mockMvc.perform(post("/api/inventory/issue")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":4,"reason":"Manual issue"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.onHandQuantity").value(21));

        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"direction":"ADJUSTMENT_OUT","reason":"Damaged carton"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.onHandQuantity").value(20));

        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":6,"referenceId":"ORD-100","reason":"Hold for order"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.quantity").value(6));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(20))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(6))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(14));

        mockMvc.perform(post("/api/inventory/issue")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":15}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"referenceId":"ORD-100"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":20,"referenceId":"ORD-OVERFLOW"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/inventory/reservations/release")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","referenceId":"ORD-100"}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RELEASED"));

        mockMvc.perform(get("/api/inventory/balances?warehouseId=" + warehouseId)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0))
                .andExpect(jsonPath("$.items[0].availableQuantity").value(20));

        mockMvc.perform(get("/api/inventory/movements?skuId=" + skuId)
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(6));

        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(otherSku, warehouseId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(skuId, otherWarehouse)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/inventory/balances").header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(patch("/api/skus/" + skuId + "/archive").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isBadRequest());

        String activeSku = createSku(sellerA.token(), productId, "INV-SKU-L");
        // Deactivate an empty warehouse (P3-8 refuses deactivate while stock remains).
        String emptyWarehouse = createWarehouse(sellerA.token(), "Empty WH", "EMPTY-1");
        mockMvc.perform(patch("/api/warehouses/" + emptyWarehouse + "/status")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"INACTIVE"}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(activeSku, emptyWarehouse)))
                .andExpect(status().isBadRequest());

        runConcurrentReservationRace(sellerA.token(), activeSku, createWarehouse(sellerA.token(), "Race WH", "RACE-1"));
    }

    private void runConcurrentReservationRace(String token, String skuId, String warehouseId) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1}
                                """.formatted(skuId, warehouseId)))
                .andExpect(status().isCreated());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Callable<Integer>> tasks = List.of(
                () -> reserveStatus(token, skuId, warehouseId, "RACE-A"),
                () -> reserveStatus(token, skuId, warehouseId, "RACE-B"));
        List<Future<Integer>> futures = executor.invokeAll(tasks);
        executor.shutdown();
        assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        assertTrue(statuses.contains(201));
        assertTrue(statuses.contains(409));
        assertEquals(2, statuses.size());
    }

    private int reserveStatus(String token, String skuId, String warehouseId, String reference) throws Exception {
        return mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"referenceId":"%s"}
                                """.formatted(skuId, warehouseId, reference)))
                .andReturn()
                .getResponse()
                .getStatus();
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
