package com.kainazi.one.order;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class OrderLifecycleConcurrencyFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderService orders;

    @Test
    void concurrentConfirmCancelWarehouseAndHoldPolicy() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Life " + suffix, "life-" + suffix + "@orders.test");
        String channel = createChannel(seller.token(), "Ch " + suffix);
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "LIFE-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WH", "LIFE-" + suffix);
        String warehouse2 = createWarehouse(seller.token(), "WH2", "LIFE2-" + suffix);
        receive(seller.token(), sku, warehouse, 20);

        // NEW order: warehouse reassignment allowed.
        String newOrder = createOrder(seller.token(), channel, sku, warehouse, 1);
        mockMvc.perform(post("/api/orders/bulk-action")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s"],"action":"ASSIGN_WAREHOUSE","warehouseId":"%s"}
                                """.formatted(newOrder, warehouse2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].success").value(true));

        // Concurrent confirm vs cancel on the same NEW order.
        // Confirm-then-cancel may both return 200 (cancel is allowed from CONFIRMED);
        // cancel-then-confirm yields 200 + 409. Final inventory must match final status.
        String raceOrder = createOrder(seller.token(), channel, sku, warehouse, 2);
        UUID raceId = UUID.fromString(raceOrder);
        List<Integer> race = runBarrier(2, List.of(
                () -> withTenant(seller, () -> orders.confirm(raceId, new OrderDtos.TransitionRequest(null))),
                () -> withTenant(
                        seller, () -> orders.cancel(raceId, new OrderDtos.CancelRequest("race cancel")))));
        assertTrue(race.stream().anyMatch(s -> s == 200));
        assertTrue(race.stream().allMatch(s -> s == 200 || s == 409));
        OrderDtos.OrderResponse raced = withTenantResult(seller, () -> orders.get(raceId));
        assertTrue(raced.status() == OrderStatus.CONFIRMED || raced.status() == OrderStatus.CANCELLED);
        if (raced.status() == OrderStatus.CONFIRMED) {
            assertEquals(1, race.stream().filter(s -> s == 200).count());
            assertTrue(race.stream().anyMatch(s -> s == 409));
            mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                            .header("Authorization", "Bearer " + seller.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].reservedQuantity").value(org.hamcrest.Matchers.greaterThan(0)));
        } else {
            mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                            .header("Authorization", "Bearer " + seller.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].reservedQuantity").value(0));
        }

        // Concurrent cancel on a confirmed order: only one succeeds.
        String cancelRaceOrder = createOrder(seller.token(), channel, sku, warehouse, 1);
        mockMvc.perform(post("/api/orders/" + cancelRaceOrder + "/confirm")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        UUID cancelRaceId = UUID.fromString(cancelRaceOrder);
        List<Integer> cancels = runBarrier(2, () -> withTenant(
                seller, () -> orders.cancel(cancelRaceId, new OrderDtos.CancelRequest("double cancel"))));
        assertEquals(1, cancels.stream().filter(s -> s == 200).count());
        assertTrue(cancels.stream().anyMatch(s -> s == 409));
        assertEquals(OrderStatus.CANCELLED, withTenantResult(seller, () -> orders.get(cancelRaceId)).status());

        // Concurrent double confirm: only one succeeds.
        String confirmOrder = createOrder(seller.token(), channel, sku, warehouse, 1);
        UUID confirmId = UUID.fromString(confirmOrder);
        List<Integer> confirms = runBarrier(2, () -> withTenant(
                seller, () -> orders.confirm(confirmId, new OrderDtos.TransitionRequest(null))));
        assertEquals(1, confirms.stream().filter(s -> s == 200).count());
        assertTrue(confirms.stream().anyMatch(s -> s == 409));

        // After confirmation, warehouse reassignment is rejected.
        mockMvc.perform(post("/api/orders/bulk-action")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s"],"action":"ASSIGN_WAREHOUSE","warehouseId":"%s"}
                                """.formatted(confirmOrder, warehouse2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].success").value(false));

        // ON_HOLD → CONFIRMED remains allowed (product policy).
        String holdOrder = createOrder(seller.token(), channel, sku, warehouse, 1);
        mockMvc.perform(post("/api/orders/" + holdOrder + "/hold")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"payment\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_HOLD"));
        mockMvc.perform(post("/api/orders/" + holdOrder + "/confirm")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void concurrentMultiSkuConfirmsWithOppositeLineOrderStayConsistent() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Life Multi " + suffix, "life-m-" + suffix + "@orders.test");
        String channel = createChannel(seller.token(), "ChM " + suffix);
        String product = createProduct(seller.token(), "Tee");
        String skuA = createSku(seller.token(), product, "LM-A-" + suffix);
        String skuB = createSku(seller.token(), product, "LM-B-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WHM", "LM-" + suffix);
        receive(seller.token(), skuA, warehouse, 5);
        receive(seller.token(), skuB, warehouse, 5);

        UUID a = UUID.fromString(skuA);
        UUID b = UUID.fromString(skuB);
        String firstSku = a.compareTo(b) < 0 ? skuA : skuB;
        String secondSku = a.compareTo(b) < 0 ? skuB : skuA;

        String orderAsc = createTwoSkuOrder(seller.token(), channel, firstSku, secondSku, warehouse, 1);
        String orderDesc = createTwoSkuOrder(seller.token(), channel, secondSku, firstSku, warehouse, 1);
        UUID ascId = UUID.fromString(orderAsc);
        UUID descId = UUID.fromString(orderDesc);

        List<Integer> statuses = runBarrier(2, List.of(
                () -> withTenant(seller, () -> orders.confirm(ascId, new OrderDtos.TransitionRequest(null))),
                () -> withTenant(seller, () -> orders.confirm(descId, new OrderDtos.TransitionRequest(null)))));
        assertTrue(statuses.stream().allMatch(s -> s == 200 || s == 409));
        assertEquals(2, statuses.stream().filter(s -> s == 200).count());

        assertEquals(OrderStatus.CONFIRMED, withTenantResult(seller, () -> orders.get(ascId)).status());
        assertEquals(OrderStatus.CONFIRMED, withTenantResult(seller, () -> orders.get(descId)).status());
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuA + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(5))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(2));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuB + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(5))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(2));
    }

    private String createTwoSkuOrder(
            String token, String channel, String sku1, String sku2, String warehouse, int qty) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"DL","postalCode":"110001","country":"IN"
                                  },
                                  "currency":"INR",
                                  "items":[
                                    {"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10,"discount":0,"tax":0},
                                    {"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10,"discount":0,"tax":0}
                                  ]
                                }
                                """.formatted(channel, sku1, warehouse, qty, sku2, warehouse, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private List<Integer> runBarrier(int threads, Runnable action) throws Exception {
        List<Runnable> actions = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            actions.add(action);
        }
        return runBarrier(threads, actions);
    }

    private List<Integer> runBarrier(int threads, List<Runnable> actions) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (Runnable action : actions) {
            futures.add(pool.submit(() -> {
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
            }));
        }
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        go.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));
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

    private <T> T withTenantResult(Session seller, java.util.concurrent.Callable<T> action) throws Exception {
        TenantContext.set(new TenantContext.TenantPrincipal(
                seller.userId(), seller.tenantId(), "OWNER", seller.email()));
        try {
            return action.call();
        } finally {
            TenantContext.clear();
        }
    }

    private String createOrder(String token, String channel, String sku, String warehouse, int qty) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"DL","postalCode":"110001","country":"IN"
                                  },
                                  "currency":"INR",
                                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10,"discount":0,"tax":0}]
                                }
                                """.formatted(channel, sku, warehouse, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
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
