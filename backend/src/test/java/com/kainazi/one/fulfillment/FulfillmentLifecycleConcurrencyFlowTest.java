package com.kainazi.one.fulfillment;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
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
class FulfillmentLifecycleConcurrencyFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FulfillmentService fulfillments;

    @Autowired
    private OrderService orderService;

    @Test
    void cancelOpenWorkBlocksFurtherFulfillmentAndDispatchIsSerialized() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Life " + suffix, "ff-life-" + suffix + "@ff.test");
        String channel = createChannel(seller.token(), "Ch " + suffix);
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFL-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WH", "FFL-" + suffix);
        receive(seller.token(), sku, warehouse, 30);

        // Cancel with no fulfillment.
        String bareOrder = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 1);
        mockMvc.perform(post("/api/orders/" + bareOrder + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"no work yet\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0));

        // Cancel with open picking; further pick/pack/dispatch rejected.
        String openOrder = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        MvcResult openFf = mockMvc.perform(post("/api/orders/" + openOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String openFfId = JsonPath.read(openFf.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(openFf.getResponse().getContentAsString(), "$.pickTasks[0].id");

        mockMvc.perform(post("/api/orders/" + openOrder + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"stop picking\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/fulfillments/" + openFfId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/fulfillments/" + openFfId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-X\"}"))
                .andExpect(status().isConflict());

        // New fulfillment on cancelled order rejected.
        mockMvc.perform(post("/api/orders/" + openOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // Partial dispatch then cancel remainder (existing product workflow).
        String partialOrder = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 3);
        MvcResult partialFf = mockMvc.perform(post("/api/orders/" + partialOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String partialFfId = JsonPath.read(partialFf.getResponse().getContentAsString(), "$.id");
        String partialPick = JsonPath.read(partialFf.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String partialItem = JsonPath.read(partialFf.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + partialPick + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + partialPick + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        MvcResult packed = mockMvc.perform(post("/api/fulfillments/" + partialFfId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-P\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packedId = JsonPath.read(packed.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packedId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentItemId":"%s","quantity":2}
                                """.formatted(partialItem)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packedId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/packages/" + packedId + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/fulfillments/" + partialFfId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("DISPATCHED"));
        mockMvc.perform(post("/api/orders/" + partialOrder + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"cancel remainder\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(28))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0));

        // Concurrent allocation of the same order line.
        String raceOrder = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        UUID raceOrderId = UUID.fromString(raceOrder);
        List<Integer> alloc = runBarrier(2, () -> withTenant(seller, () -> fulfillments.create(
                raceOrderId, new FulfillmentDtos.CreateFulfillmentRequest(List.of()))));
        assertEquals(1, alloc.stream().filter(s -> s == 200 || s == 201).count());
        assertTrue(alloc.stream().anyMatch(s -> s == 409));
        mockMvc.perform(get("/api/fulfillments?orderId=" + raceOrder)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        // Concurrent + duplicate dispatch of the same package.
        String dispOrder = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        MvcResult dispFf = mockMvc.perform(post("/api/orders/" + dispOrder + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String dispFfId = JsonPath.read(dispFf.getResponse().getContentAsString(), "$.id");
        String dispPick = JsonPath.read(dispFf.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String dispItem = JsonPath.read(dispFf.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + dispPick + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + dispPick + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        MvcResult dispPkg = mockMvc.perform(post("/api/fulfillments/" + dispFfId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-D\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String dispPkgId = JsonPath.read(dispPkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + dispPkgId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentItemId":"%s","quantity":2}
                                """.formatted(dispItem)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + dispPkgId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());

        UUID packageUuid = UUID.fromString(dispPkgId);
        List<Integer> dispatches = runBarrier(2, () -> withTenant(
                seller,
                () -> fulfillments.dispatch(packageUuid, new FulfillmentDtos.DispatchRequest("Carrier", "TRK"))));
        assertEquals(1, dispatches.stream().filter(s -> s == 200).count());
        assertTrue(dispatches.stream().anyMatch(s -> s == 409));

        mockMvc.perform(post("/api/packages/" + dispPkgId + "/dispatch")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(26))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(2));
    }

    @Test
    void concurrentCancelAndDispatchSerializeWithoutDoubleRelease() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Race " + suffix, "ff-race-" + suffix + "@ff.test");
        String channel = createChannel(seller.token(), "Ch " + suffix);
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFR-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WH", "FFR-" + suffix);
        receive(seller.token(), sku, warehouse, 10);

        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String ffId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String itemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pickId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickId + "/complete")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + ffId + "/packages")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX-R\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String pkgId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + pkgId + "/items")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fulfillmentItemId\":\"%s\",\"quantity\":2}".formatted(itemId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + pkgId + "/pack")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());

        UUID fulfillmentUuid = UUID.fromString(ffId);
        UUID packageUuid = UUID.fromString(pkgId);
        List<Integer> raced = runBarrier(
                2,
                List.of(
                        () -> withTenant(
                                seller,
                                () -> fulfillments.cancel(
                                        fulfillmentUuid, new FulfillmentDtos.CancelRequest("race cancel"))),
                        () -> withTenant(
                                seller,
                                () -> fulfillments.dispatch(
                                        packageUuid, new FulfillmentDtos.DispatchRequest("Carrier", "RACE")))));
        assertEquals(1, raced.stream().filter(s -> s == 200).count());
        assertTrue(raced.stream().anyMatch(s -> s == 409));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0));
        // Exactly one of cancel or dispatch wins; stock either stays on-hand (cancel) or drops by 2 (dispatch).
        MvcResult balance = mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andReturn();
        int onHand = JsonPath.read(balance.getResponse().getContentAsString(), "$.items[0].onHandQuantity");
        assertTrue(onHand == 10 || onHand == 8, "onHand was " + onHand);
    }

    @Test
    void concurrentFulfillmentCancelAndOrderCancelShareOrderThenInventoryLockOrder() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF OrdCan " + suffix, "ff-ordcan-" + suffix + "@ff.test");
        String channel = createChannel(seller.token(), "ChOC " + suffix);
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFOC-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WHOC", "FFOC-" + suffix);
        receive(seller.token(), sku, warehouse, 10);

        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 2);
        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String ffId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        UUID orderUuid = UUID.fromString(orderId);
        UUID fulfillmentUuid = UUID.fromString(ffId);

        List<Integer> raced = runBarrier(
                2,
                List.of(
                        () -> withTenant(
                                seller,
                                () -> fulfillments.cancel(
                                        fulfillmentUuid, new FulfillmentDtos.CancelRequest("ff cancel"))),
                        () -> withTenant(
                                seller,
                                () -> orderService.cancel(
                                        orderUuid, new OrderDtos.CancelRequest("order cancel")))));
        assertTrue(raced.stream().allMatch(s -> s == 200 || s == 409), "statuses=" + raced);
        assertTrue(raced.stream().anyMatch(s -> s == 200));

        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(0));
        mockMvc.perform(get("/api/fulfillments/" + ffId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void concurrentPickCompleteSerializesOnOrderLock() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("FF Pick " + suffix, "ff-pick-" + suffix + "@ff.test");
        String channel = createChannel(seller.token(), "ChP " + suffix);
        String product = createProduct(seller.token(), "Tee");
        String sku = createSku(seller.token(), product, "FFP-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WHP", "FFP-" + suffix);
        receive(seller.token(), sku, warehouse, 10);

        String orderId = createAndConfirmOrder(seller.token(), channel, sku, warehouse, 3);
        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String ffId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        UUID pickUuid = UUID.fromString(pickId);

        mockMvc.perform(post("/api/pick-tasks/" + pickId + "/pick")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk());

        List<Integer> completes = runBarrier(
                2,
                () -> withTenant(seller, () -> fulfillments.completePick(pickUuid)));
        assertEquals(1, completes.stream().filter(s -> s == 200).count());
        assertTrue(completes.stream().anyMatch(s -> s == 409));

        mockMvc.perform(get("/api/fulfillments/" + ffId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pickTasks[0].pickedQuantity").value(3))
                .andExpect(jsonPath("$.pickTasks[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.items[0].pickedQuantity").value(3));
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10))
                .andExpect(jsonPath("$.items[0].reservedQuantity").value(3));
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
                                    "line1":"1 Road","city":"Delhi","state":"DL","postalCode":"110001","country":"IN"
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
