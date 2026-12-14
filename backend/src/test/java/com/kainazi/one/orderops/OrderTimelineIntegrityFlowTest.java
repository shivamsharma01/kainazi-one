package com.kainazi.one.orderops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.tenancy.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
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
class OrderTimelineIntegrityFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FulfillmentBatchService batches;

    @Autowired
    private OrderActivityEventRepository activityEvents;

    @Test
    void bulkAddToBatchAndRetriesDoNotDuplicateEventsAndPayloadsAreValidJson() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("TL " + suffix, "owner-tl-" + suffix + "@ops.test");
        String channel = createChannel(seller.token(), "TL Ch");
        String product = createProduct(seller.token(), "TL Tee");
        String sku = createSku(seller.token(), product, "TL-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "TL WH", "TL-" + suffix);
        receive(seller.token(), sku, warehouse, 20);

        String orderId = createOrder(seller.token(), channel, sku, warehouse, 2);
        MvcResult batchCreated = mockMvc.perform(post("/api/order-ops/batches")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseId\":\"%s\"}".formatted(warehouse)))
                .andExpect(status().isOk())
                .andReturn();
        String batchId = JsonPath.read(batchCreated.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/orders/bulk-action")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s"],"action":"ADD_TO_BATCH","batchId":"%s"}
                                """.formatted(orderId, batchId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].success").value(true));

        // Retry enroll (idempotent membership) must not add another ORDER_ADDED_TO_BATCH.
        mockMvc.perform(post("/api/order-ops/batches/" + batchId + "/orders")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderIds\":[\"%s\"]}".formatted(orderId)))
                .andExpect(status().isOk());

        List<OrderActivityEvent> added = activityEvents
                .findByTenantIdAndOrderIdOrderByCreatedAtAsc(
                        UUID.fromString(seller.tenantId()), UUID.fromString(orderId))
                .stream()
                .filter(e -> "ORDER_ADDED_TO_BATCH".equals(e.getEventType()))
                .toList();
        assertThat(added).hasSize(1);
        assertThat(added.get(0).getIdempotencyKey()).startsWith("ORDER_ADDED_TO_BATCH:");
        String metaJson = added.get(0).getMetadataJson();
        assertThat(metaJson).contains("\"batchId\":\"" + batchId + "\"");
        assertThat(metaJson).contains("\"batchNumber\":");
        assertThat(JsonPath.<String>read(metaJson, "$.batchId")).isEqualTo(batchId);

        // Failed cancel must not leave a CANCELLATION success event.
        long beforeCancel = countType(seller.tenantId(), orderId, "CANCELLATION");
        mockMvc.perform(post("/api/orders/" + orderId + "/cancel")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());
        assertThat(countType(seller.tenantId(), orderId, "CANCELLATION")).isEqualTo(beforeCancel);

        // Confirm records STATUS_CHANGED with valid JSON; timeline remains readable.
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"ok\\nnext\"}"))
                .andExpect(status().isOk());

        MvcResult timeline = mockMvc.perform(get("/api/order-ops/orders/" + orderId + "/timeline")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> events = JsonPath.read(timeline.getResponse().getContentAsString(), "$");
        assertThat(events).isNotEmpty();
        Map<String, Long> byType = events.stream()
                .collect(Collectors.groupingBy(e -> (String) e.get("eventType"), Collectors.counting()));
        assertThat(byType.get("ORDER_ADDED_TO_BATCH")).isEqualTo(1L);
        assertThat(byType.get("ORDER_CREATED")).isEqualTo(1L);
        for (Map<String, Object> event : events) {
            Object raw = event.get("metadataJson");
            if (raw != null) {
                // Metadata must be parseable object JSON (JsonPath throws if invalid).
                JsonPath.read(raw.toString(), "$");
            }
        }
    }

    @Test
    void concurrentEnrollRecordsSingleAddedEvent() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("TLC " + suffix, "owner-tlc-" + suffix + "@ops.test");
        String channel = createChannel(seller.token(), "TLC Ch");
        String product = createProduct(seller.token(), "TLC Tee");
        String sku = createSku(seller.token(), product, "TLC-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "TLC WH", "TLC-" + suffix);
        receive(seller.token(), sku, warehouse, 10);
        String orderId = createOrder(seller.token(), channel, sku, warehouse, 1);
        MvcResult batchCreated = mockMvc.perform(post("/api/order-ops/batches")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseId\":\"%s\"}".formatted(warehouse)))
                .andExpect(status().isOk())
                .andReturn();
        String batchId = JsonPath.read(batchCreated.getResponse().getContentAsString(), "$.id");

        UUID orderUuid = UUID.fromString(orderId);
        UUID batchUuid = UUID.fromString(batchId);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                TenantContext.set(new TenantContext.TenantPrincipal(
                        UUID.fromString(seller.userId()),
                        UUID.fromString(seller.tenantId()),
                        "OWNER",
                        seller.email()));
                try {
                    ready.countDown();
                    go.await(30, TimeUnit.SECONDS);
                    batches.enroll(batchUuid, orderUuid);
                } finally {
                    TenantContext.clear();
                }
                return null;
            }));
        }
        assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
        go.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        long added = activityEvents
                .findByTenantIdAndOrderIdOrderByCreatedAtAsc(
                        UUID.fromString(seller.tenantId()), orderUuid)
                .stream()
                .filter(e -> "ORDER_ADDED_TO_BATCH".equals(e.getEventType()))
                .count();
        assertThat(added).isEqualTo(1);
    }

    private long countType(String tenantId, String orderId, String type) {
        return activityEvents
                .findByTenantIdAndOrderIdOrderByCreatedAtAsc(UUID.fromString(tenantId), UUID.fromString(orderId))
                .stream()
                .filter(e -> type.equals(e.getEventType()))
                .count();
    }

    private record Session(String token, String userId, String tenantId, String email) {}

    private Session register(String company, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"%s","displayName":"Owner","email":"%s","password":"password1"}
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                JsonPath.read(body, "$.user.userId"),
                JsonPath.read(body, "$.user.tenantId"),
                email);
    }

    private String createChannel(String token, String name) throws Exception {
        String id = JsonPath.read(mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"MYNTRA\",\"displayName\":\"%s\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private String createProduct(String token, String name) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
    }

    private String createSku(String token, String productId, String code) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerSkuCode\":\"%s\"}".formatted(code)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
    }

    private String createWarehouse(String token, String name, String code) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","code":"%s","addressLine1":"1 St","city":"Delhi","state":"DL",
                                 "postalCode":"110001","country":"IN"}
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
    }

    private void receive(String token, String sku, String warehouse, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(sku, warehouse, qty)))
                .andExpect(status().isCreated());
    }

    private String createOrder(String token, String channel, String sku, String warehouse, int qty) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/orders")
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
                .andReturn()
                .getResponse()
                .getContentAsString(), "$.id");
    }
}
