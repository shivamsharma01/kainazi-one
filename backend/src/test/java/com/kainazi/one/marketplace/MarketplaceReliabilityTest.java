package com.kainazi.one.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionRepository;
import com.kainazi.one.tenancy.TenantContext;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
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

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MarketplaceReliabilityTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MarketplaceSyncService syncs;

    @Autowired
    private MarketplaceSyncTx syncTx;

    @Autowired
    private MarketplaceSyncOperationRepository operations;

    @Autowired
    private ChannelConnectionRepository connections;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void failedInventoryPushPersistsFailedOperationAndException() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Rel A " + suffix, "owner-rel-" + suffix + "@mkt.test");
        String connectionId = activateMock(seller, suffix, "{\"apiKey\":\"k\",\"failInventory\":true}");

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/inventory/push")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey":"inv-fail-%s",
                                  "items":[{"externalSkuId":"S1","externalWarehouseId":"W1","availableQuantity":1}]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isBadGateway());

        mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("FAILED_RETRYABLE"))
                .andExpect(jsonPath("$.items[0].lastErrorMessage").exists());

        MvcResult sync = mockMvc.perform(get("/api/marketplace/sync-operations?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andReturn();
        String syncId = JsonPath.read(sync.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(get("/api/marketplace/sync-operations/" + syncId + "/attempts")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("FAILED_RETRYABLE"));

        mockMvc.perform(get("/api/order-ops/exceptions?status=OPEN&type=MARKETPLACE_SYNC_FAILED")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));

        // Retry failure must not duplicate unresolved exception
        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/inventory/push")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey":"inv-fail-%s",
                                  "items":[{"externalSkuId":"S1","externalWarehouseId":"W1","availableQuantity":1}]
                                }
                                """.formatted(suffix)))
                .andExpect(status().isBadGateway());

        mockMvc.perform(get("/api/order-ops/exceptions?status=OPEN&type=MARKETPLACE_SYNC_FAILED")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));

        String exceptionId = JsonPath.read(
                mockMvc.perform(get("/api/order-ops/exceptions?status=OPEN&type=MARKETPLACE_SYNC_FAILED")
                                .header("Authorization", "Bearer " + seller.token()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].id");
        mockMvc.perform(post("/api/order-ops/exceptions/" + exceptionId + "/resolve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"fixed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
    }

    @Test
    void orderUpdatedIsIgnoredNotSucceeded() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Rel B " + suffix, "owner-upd-" + suffix + "@mkt.test");
        String connectionId = activateMock(seller, suffix, "{\"apiKey\":\"k\"}");

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_UPDATED",
                                  "externalEventId":"upd-%s",
                                  "externalResourceId":"ORD-%s",
                                  "sanitizedPayload":"{\\"status\\":\\"X\\"}"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.processingStatus").value("IGNORED"))
                .andExpect(jsonPath("$.processingError", org.hamcrest.Matchers.containsString("unsupported")))
                .andExpect(jsonPath("$.replayEligible").value(false));

        String ignoredId = JsonPath.read(
                mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                                .header("Authorization", "Bearer " + seller.token()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].id");
        mockMvc.perform(post("/api/marketplace/inbound-events/" + ignoredId + "/replay")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", org.hamcrest.Matchers.containsString("Unsupported")));
    }

    @Test
    void inboundFailureRetainsEventAndReplayIsIdempotentForOrders() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Rel C " + suffix, "owner-inb-" + suffix + "@mkt.test");
        String connectionId = activateMock(seller, suffix, "{\"apiKey\":\"k\"}");

        MvcResult failed = mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_CREATED",
                                  "externalEventId":"miss-%s",
                                  "externalResourceId":"MISSING-%s"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isNotFound())
                .andReturn();
        // Event must exist even though processing failed
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].processingStatus").value("FAILED"))
                .andExpect(jsonPath("$.items[0].externalEventId").value("miss-" + suffix));

        String eventId = JsonPath.read(
                mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                                .header("Authorization", "Bearer " + seller.token()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].id");

        // Duplicate delivery of same externalEventId while FAILED reuses row
        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_CREATED",
                                  "externalEventId":"miss-%s",
                                  "externalResourceId":"MISSING-%s"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        // Replay without seeding still fails but keeps single event
        mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].processingStatus").value("FAILED"))
                .andExpect(jsonPath("$.items[0].replayEligible").value(true));
        assertThat(failed).isNotNull();
    }

    @Test
    void succeededInboundEventCannotReplayAndStaleProcessingCanBeRecovered() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Rel E " + suffix, "owner-inb2-" + suffix + "@mkt.test");
        String connectionId = activateMock(seller, suffix, "{\"apiKey\":\"k\"}");

        String product = createProduct(seller.token(), "Inbound Tee " + suffix);
        String sku = createSku(seller.token(), product, "INB-SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "Delhi", "INB-WH-" + suffix);
        mockMvc.perform(post("/api/skus/" + sku + "/mappings")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelConnectionId\":\"%s\",\"externalSkuId\":\"EXT-SKU-1\"}".formatted(connectionId)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/warehouses/" + warehouse + "/mappings")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelConnectionId\":\"%s\",\"externalWarehouseId\":\"EXT-WH-1\"}"
                                .formatted(connectionId)))
                .andExpect(status().isCreated());

        String externalOrderId = "MOCK-INB-" + suffix;
        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/seed-order")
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
                                    "quantity":1,
                                    "unitPrice":10.00
                                  }]
                                }
                                """.formatted(externalOrderId)))
                .andExpect(status().isCreated());

        MvcResult ingested = mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_CREATED",
                                  "externalEventId":"ok-%s",
                                  "externalResourceId":"%s"
                                }
                                """.formatted(suffix, externalOrderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.processingStatus").value("SUCCEEDED"))
                .andExpect(jsonPath("$.replayEligible").value(false))
                .andReturn();
        String eventId = JsonPath.read(ingested.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", org.hamcrest.Matchers.containsString("Successfully processed")));
        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));

        jdbc.update(
                "update marketplace_inbound_events set processing_status='PROCESSING', updated_at='2000-01-01 00:00:00' where id=?",
                eventId);
        mockMvc.perform(get("/api/marketplace/inbound-events/" + eventId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.processingStatus").value("PROCESSING"))
                .andExpect(jsonPath("$.replayEligible").value(true));
        mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingStatus").value("SUCCEEDED"));
        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    void concurrentReplayOfFailedEventDoesNotDoubleProcess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Rel F " + suffix, "owner-inb3-" + suffix + "@mkt.test");
        String connectionId = activateMock(seller, suffix, "{\"apiKey\":\"k\"}");

        mockMvc.perform(post("/api/marketplace/connections/" + connectionId + "/mock/events")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventType":"ORDER_CREATED",
                                  "externalEventId":"race-%s",
                                  "externalResourceId":"MISSING-%s"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isNotFound());
        String eventId = JsonPath.read(
                mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                                .header("Authorization", "Bearer " + seller.token()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].id");

        CountDownLatch ready = new CountDownLatch(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger processed = new AtomicInteger();
        try {
            Runnable worker = () -> {
                try {
                    ready.countDown();
                    ready.await();
                    int status = mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay")
                                    .header("Authorization", "Bearer " + seller.token()))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                    if (status == 409) {
                        conflicts.incrementAndGet();
                    } else {
                        processed.incrementAndGet();
                    }
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            };
            Future<?> a = pool.submit(worker);
            Future<?> b = pool.submit(worker);
            a.get();
            b.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(processed.get() + conflicts.get()).isEqualTo(2);
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].processingStatus").value("FAILED"));
    }

    @Test
    void abandonedLeaseRecoveryAndExclusiveOwnership() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Rel D " + suffix, "owner-lease-" + suffix + "@mkt.test");
        String connectionId = activateMock(seller, suffix, "{\"apiKey\":\"k\"}");
        ChannelConnection connection = connections
                .findById(UUID.fromString(connectionId))
                .orElseThrow();

        TenantContext.set(new TenantContext.TenantPrincipal(
                UUID.fromString(seller.userId()), UUID.fromString(seller.tenantId()), "OWNER", seller.email()));
        try {
            MarketplaceSyncOperation op = syncTx.beginCommitted(
                    connection,
                    SyncOperationType.INVENTORY_SYNC,
                    SyncDirection.OUTBOUND,
                    "lease-key-" + suffix,
                    UUID.randomUUID().toString(),
                    "worker-a");
            assertThat(op.getStatus()).isEqualTo(SyncStatus.PROCESSING);

            AtomicInteger conflicts = new AtomicInteger();
            AtomicInteger wins = new AtomicInteger();
            CountDownLatch ready = new CountDownLatch(2);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<?> f1 = pool.submit(() -> claimWorker(connection, "lease-key-" + suffix, seller, ready, wins, conflicts));
                Future<?> f2 = pool.submit(() -> claimWorker(connection, "lease-key-" + suffix, seller, ready, wins, conflicts));
                f1.get();
                f2.get();
            } finally {
                pool.shutdownNow();
            }
            assertThat(wins.get()).isZero();
            assertThat(conflicts.get()).isEqualTo(2);

            // Expire lease without auto-retrying external work
            op = operations.findById(op.getId()).orElseThrow();
            op.overrideLeaseExpiresAt(Instant.now().minusSeconds(60));
            operations.save(op);
            assertThat(syncs.recoverAbandoned(op.getId())).isTrue();
            MarketplaceSyncOperation recovered = operations.findById(op.getId()).orElseThrow();
            assertThat(recovered.getStatus()).isEqualTo(SyncStatus.RETRY_SCHEDULED);
            assertThat(recovered.getLastErrorCode()).isEqualTo("LEASE_EXPIRED");

            // Explicit retry after expiry may claim again (no automatic external call here)
            MarketplaceSyncOperation retried = syncTx.beginCommitted(
                    connection,
                    SyncOperationType.INVENTORY_SYNC,
                    SyncDirection.OUTBOUND,
                    "lease-key-" + suffix,
                    UUID.randomUUID().toString(),
                    "worker-b");
            assertThat(retried.getStatus()).isEqualTo(SyncStatus.PROCESSING);
            assertThat(retried.getAttemptCount()).isGreaterThan(1);
        } finally {
            TenantContext.clear();
        }
    }

    private void claimWorker(
            ChannelConnection connection,
            String key,
            Session seller,
            CountDownLatch ready,
            AtomicInteger wins,
            AtomicInteger conflicts) {
        TenantContext.set(new TenantContext.TenantPrincipal(
                UUID.fromString(seller.userId()), UUID.fromString(seller.tenantId()), "OWNER", seller.email()));
        try {
            ready.countDown();
            ready.await();
            try {
                syncTx.beginCommitted(
                        connection,
                        SyncOperationType.INVENTORY_SYNC,
                        SyncDirection.OUTBOUND,
                        key,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString());
                wins.incrementAndGet();
            } catch (Exception ex) {
                conflicts.incrementAndGet();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            TenantContext.clear();
        }
    }

    private String activateMock(Session seller, String suffix, String credentialsJson) throws Exception {
        String connectionId = createChannel(seller.token(), "MOCK", "Mock Rel " + suffix, "rel-" + suffix);
        mockMvc.perform(patch("/api/channels/" + connectionId + "/status")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/marketplace/connections/" + connectionId + "/credentials")
                        .header("Authorization", "Bearer " + seller.token())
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
                JsonPath.read(body, "$.user.userId").toString(),
                JsonPath.read(body, "$.user.tenantId").toString(),
                email);
    }

    private record Session(String token, String userId, String tenantId, String email) {}
}
