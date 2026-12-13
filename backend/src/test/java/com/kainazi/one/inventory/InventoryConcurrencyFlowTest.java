package com.kainazi.one.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class InventoryConcurrencyFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InventoryService inventory;

    @Autowired
    private InventoryBalanceRepository balances;

    @Test
    void concurrentReleaseConsumeAndFirstReceiptsStayConsistent() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Inv Conc " + suffix, "owner-conc-" + suffix + "@inventory.test");
        String productId = createProduct(seller.token(), "Conc Product " + suffix);
        String skuId = createSku(seller.token(), productId, "CONC-SKU-" + suffix);
        String warehouseId = createWarehouse(seller.token(), "Conc WH " + suffix, "CONC-" + suffix);
        UUID sku = UUID.fromString(skuId);
        UUID warehouse = UUID.fromString(warehouseId);

        receive(seller.token(), skuId, warehouseId, 20);
        reserve(seller.token(), skuId, warehouseId, 5, "MANUAL-REL-" + suffix);
        reserve(seller.token(), skuId, warehouseId, 5, "MANUAL-CON-" + suffix);
        reserve(seller.token(), skuId, warehouseId, 4, "MANUAL-MIX-" + suffix);

        // Two concurrent releases of the same reservation: exactly one succeeds.
        List<Integer> releaseStatuses = runBarrier(2, () -> {
            withTenant(seller, () -> inventory.release(new InventoryDtos.ReleaseReservationRequest(
                    sku, warehouse, "MANUAL-REL-" + suffix, "race")));
        });
        assertTrue(releaseStatuses.contains(200));
        assertTrue(releaseStatuses.stream().anyMatch(s -> s == 409 || s == 404));

        // Two concurrent consumes of the same reservation: exactly one succeeds.
        List<Integer> consumeStatuses = runBarrier(2, () -> {
            withTenant(seller, () -> inventory.consumeReservation(new InventoryDtos.ConsumeReservationRequest(
                    sku, warehouse, 5, "MANUAL-CON-" + suffix, "pkg-" + suffix, "race")));
        });
        assertTrue(consumeStatuses.contains(200));
        assertTrue(consumeStatuses.stream().anyMatch(s -> s == 409 || s == 404));

        // Concurrent release vs consume on the same reservation.
        List<Integer> mixStatuses = runBarrier(2, List.of(
                () -> withTenant(seller, () -> inventory.release(new InventoryDtos.ReleaseReservationRequest(
                        sku, warehouse, "MANUAL-MIX-" + suffix, "race"))),
                () -> withTenant(seller, () -> inventory.consumeReservation(new InventoryDtos.ConsumeReservationRequest(
                        sku, warehouse, 4, "MANUAL-MIX-" + suffix, "pkg-mix-" + suffix, "race")))));
        assertEquals(1, mixStatuses.stream().filter(s -> s == 200).count());
        assertTrue(mixStatuses.stream().anyMatch(s -> s == 409 || s == 404));

        MvcResult balance = mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId + "&warehouseId=" + warehouseId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andReturn();
        int onHand = JsonPath.read(balance.getResponse().getContentAsString(), "$.items[0].onHandQuantity");
        int reserved = JsonPath.read(balance.getResponse().getContentAsString(), "$.items[0].reservedQuantity");
        // After double-release/consume races: 5 units consumed for sure; mix either releases (15) or consumes (11).
        assertEquals(0, reserved);
        assertTrue(onHand == 15 || onHand == 11);

        // Concurrent first receipts for a new SKU/warehouse pair.
        String sku2 = createSku(seller.token(), productId, "CONC-SKU2-" + suffix);
        String wh2 = createWarehouse(seller.token(), "Conc WH2 " + suffix, "CONC2-" + suffix);
        UUID sku2Id = UUID.fromString(sku2);
        UUID wh2Id = UUID.fromString(wh2);
        AtomicInteger receiptOk = new AtomicInteger();
        runBarrier(4, () -> {
            withTenant(seller, () -> {
                inventory.receive(new InventoryDtos.StockMoveRequest(sku2Id, wh2Id, 3, "open", "r-" + suffix));
                receiptOk.incrementAndGet();
            });
        });
        assertEquals(4, receiptOk.get());
        assertTrue(balances.findByTenantIdAndSkuIdAndWarehouseId(seller.tenantId(), sku2Id, wh2Id).isPresent());
        MvcResult opened = mockMvc.perform(get("/api/inventory/balances?skuId=" + sku2 + "&warehouseId=" + wh2)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(12, (int) JsonPath.read(opened.getResponse().getContentAsString(), "$.items[0].onHandQuantity"));

        // Crossed multi-item reserve order: complete or conflict without corrupting stock.
        String skuA = createSku(seller.token(), productId, "CONC-A-" + suffix);
        String skuB = createSku(seller.token(), productId, "CONC-B-" + suffix);
        receive(seller.token(), skuA, warehouseId, 1);
        receive(seller.token(), skuB, warehouseId, 1);
        UUID a = UUID.fromString(skuA);
        UUID b = UUID.fromString(skuB);
        // Ensure A < B lexicographically for deterministic opposite ordering in threads.
        UUID first = a.compareTo(b) < 0 ? a : b;
        UUID second = a.compareTo(b) < 0 ? b : a;
        List<Integer> crossed = runBarrier(2, List.of(
                () -> withTenant(seller, () -> {
                    inventory.reserve(new InventoryDtos.ReserveRequest(first, warehouse, 1, "X1-" + suffix, null));
                    inventory.reserve(new InventoryDtos.ReserveRequest(second, warehouse, 1, "X1-" + suffix, null));
                }),
                () -> withTenant(seller, () -> {
                    inventory.reserve(new InventoryDtos.ReserveRequest(second, warehouse, 1, "X2-" + suffix, null));
                    inventory.reserve(new InventoryDtos.ReserveRequest(first, warehouse, 1, "X2-" + suffix, null));
                })));
        assertTrue(crossed.stream().allMatch(s -> s == 200 || s == 409));
        assertBalanceNonNegative(seller.token(), skuA, warehouseId);
        assertBalanceNonNegative(seller.token(), skuB, warehouseId);

        // Generic release cannot touch order-owned reservations.
        String orderId = createConfirmedOrder(seller, skuId, warehouseId, suffix);
        mockMvc.perform(post("/api/inventory/reservations/release")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","referenceId":"%s"}
                                """.formatted(skuId, warehouseId, orderId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId + "&warehouseId=" + warehouseId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    private List<Integer> runBarrier(int threads, Runnable action) throws Exception {
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            actions.add(action);
        }
        return runBarrier(threads, actions);
    }

    private List<Integer> runBarrier(int threads, List<Runnable> actions) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (Runnable action : actions) {
            tasks.add(() -> {
                ready.countDown();
                go.await(30, TimeUnit.SECONDS);
                try {
                    action.run();
                    return 200;
                } catch (ApiException ex) {
                    return ex.getStatus();
                } catch (OptimisticLockingFailureException | PessimisticLockingFailureException ex) {
                    return 409;
                } catch (RuntimeException ex) {
                    Throwable cause = ex;
                    while (cause != null) {
                        if (cause instanceof ApiException api) {
                            return api.getStatus();
                        }
                        if (cause instanceof OptimisticLockingFailureException
                                || cause instanceof PessimisticLockingFailureException) {
                            return 409;
                        }
                        cause = cause.getCause();
                    }
                    throw ex;
                }
            });
        }
        ready.await(30, TimeUnit.SECONDS);
        go.countDown();
        List<Future<Integer>> futures = executor.invokeAll(tasks);
        executor.shutdown();
        assertTrue(executor.awaitTermination(60, TimeUnit.SECONDS));
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        return statuses;
    }

    private void withTenant(Session seller, Runnable action) {
        TenantContext.set(new TenantContext.TenantPrincipal(
                seller.userId(), seller.tenantId(), "OWNER", seller.email()));
        try {
            action.run();
        } finally {
            TenantContext.clear();
        }
    }

    private void assertBalanceNonNegative(String token, String skuId, String warehouseId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId + "&warehouseId=" + warehouseId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        int onHand = JsonPath.read(result.getResponse().getContentAsString(), "$.items[0].onHandQuantity");
        int reserved = JsonPath.read(result.getResponse().getContentAsString(), "$.items[0].reservedQuantity");
        assertTrue(onHand >= 0);
        assertTrue(reserved >= 0);
        assertTrue(reserved <= onHand);
    }

    private String createConfirmedOrder(Session seller, String skuId, String warehouseId, String suffix)
            throws Exception {
        receive(seller.token(), skuId, warehouseId, 2);
        String channelId = createChannel(seller.token(), "Conc Channel " + suffix);
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 St",
                                    "city":"Delhi",
                                    "state":"DL",
                                    "postalCode":"110001",
                                    "country":"IN"
                                  },
                                  "currency":"INR",
                                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":1,"unitPrice":10,"discount":0,"tax":0}]
                                }
                                """.formatted(channelId, skuId, warehouseId)))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        return orderId;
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

    private void receive(String token, String skuId, String warehouseId, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(skuId, warehouseId, qty)))
                .andExpect(status().isCreated());
    }

    private void reserve(String token, String skuId, String warehouseId, int qty, String ref) throws Exception {
        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d,"referenceId":"%s"}
                                """.formatted(skuId, warehouseId, qty, ref)))
                .andExpect(status().isCreated());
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
        String body = result.getResponse().getContentAsString();
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                UUID.fromString(JsonPath.read(body, "$.user.userId")),
                UUID.fromString(JsonPath.read(body, "$.user.tenantId")),
                email);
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
                                  "addressLine1":"1 Road",
                                  "city":"Delhi",
                                  "state":"DL",
                                  "postalCode":"110001",
                                  "country":"IN"
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private record Session(String token, UUID userId, UUID tenantId, String email) {
    }
}
