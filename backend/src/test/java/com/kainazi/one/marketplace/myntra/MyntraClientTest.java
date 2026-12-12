package com.kainazi.one.marketplace.myntra;

import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.CONNECTION;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.MAPPER;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.TENANT;
import static com.kainazi.one.marketplace.myntra.MyntraTestFixtures.mockify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kainazi.one.marketplace.adapter.MarketplaceModels.AuthResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InventoryUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.OutboundResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MyntraClientTest {

    private static final String TOKEN_JSON = "{\"access_token\":\"%s\",\"refresh_token\":\"%s\",\"expires_in\":3600}";

    private MyntraTestServer server;
    private MyntraProperties properties;
    private InMemoryMyntraCredentialStore store;
    private MyntraClient client;
    private MyntraMarketplaceAdapter adapter;
    private final AtomicInteger generated = new AtomicInteger();

    @BeforeEach
    void setUp() {
        server = new MyntraTestServer();
        properties = MyntraTestFixtures.properties();
        store = new InMemoryMyntraCredentialStore();
        MyntraRequestFactory factory = new MyntraRequestFactory(MAPPER, properties);
        MyntraHttpTransport transport = new MyntraHttpTransport(properties, new MyntraRateLimiter(properties));
        MyntraTokenManager tokens = new MyntraTokenManager(factory, transport, store, MAPPER, properties);
        client = new MyntraClient(factory, transport, tokens, properties);
        adapter = new MyntraMarketplaceAdapter(client, properties, MAPPER);
        server.on("POST /authorization/generate_token", request -> {
            int n = generated.incrementAndGet();
            return MyntraTestServer.Reply.json(200, TOKEN_JSON.formatted("access-" + n, "refresh-" + n));
        });
        server.on("PUT /partner/v4/inventory/update", 200, "{}");
        store.put(mockify(server.baseUrl()));
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private MyntraCredentials credentials() {
        return store.get(CONNECTION);
    }

    private List<MyntraDtos.InventoryItem> items(int count) {
        List<MyntraDtos.InventoryItem> items = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            items.add(new MyntraDtos.InventoryItem("SKU" + i, "WH1", i, 3));
        }
        return items;
    }

    @Test
    void authenticatePersistsTokensAndExpiryThroughTheStore() {
        MyntraTokenManager.TokenResult result = client.authenticate(credentials());

        assertThat(result.success()).isTrue();
        assertThat(result.expiresAt()).isNotNull();
        MyntraCredentials saved = store.get(CONNECTION);
        assertThat(saved.accessToken()).isEqualTo("access-1");
        assertThat(saved.refreshToken()).isEqualTo("refresh-1");
        var request = server.requestsTo("POST", "/authorization/generate_token").get(0);
        assertThat(request.header("secret_key")).isEqualTo("test-secret");
        assertThat(request.header("mocking-partner-name")).isEqualTo("test-partner");
        assertThat(MAPPER.readTree(request.body()).get("merchant_id").asString()).isEqualTo("TEST-MERCHANT");
    }

    @Test
    void authenticationFailsClearlyWhenResponseHasNoRecognizableToken() {
        server.on("POST /authorization/generate_token", 200, "{\"hello\":\"world\"}");

        MyntraTokenManager.TokenResult result = client.authenticate(credentials());

        assertThat(result.success()).isFalse();
        assertThat(result.errorCode()).isEqualTo(MyntraException.AUTH_FAILED);
        assertThat(result.errorMessage()).contains("unverified");
        assertThat(store.saves.get()).isZero();
    }

    @Test
    void authenticationMapsUpstreamRejectionWithoutLeakingTheKey() {
        server.on("POST /authorization/generate_token", 401, "{\"error\":\"bad key test-secret\"}");

        MyntraTokenManager.TokenResult result = client.authenticate(credentials());

        assertThat(result.success()).isFalse();
        assertThat(result.errorCode()).isEqualTo(MyntraException.AUTH_REJECTED);
        assertThat(result.errorMessage()).doesNotContain("test-secret");
    }

    @Test
    void inventoryIsSplitIntoBatchesOfAtMostTenSkus() {
        List<MyntraResponse> responses = client.updateInventory(credentials(), items(25), false);

        assertThat(responses).hasSize(3);
        List<MyntraTestServer.Recorded> calls = server.requestsTo("PUT", "/partner/v4/inventory/update");
        assertThat(calls).hasSize(3);
        assertThat(MAPPER.readTree(calls.get(0).body())).hasSize(10);
        assertThat(MAPPER.readTree(calls.get(1).body())).hasSize(10);
        assertThat(MAPPER.readTree(calls.get(2).body())).hasSize(5);
        // order preserved across batches
        assertThat(MAPPER.readTree(calls.get(2).body()).get(0).get("sku").asString()).isEqualTo("SKU21");
        // token generated once and reused
        assertThat(generated.get()).isEqualTo(1);
        assertThat(calls).allSatisfy(call -> assertThat(call.header("access_token")).isEqualTo("access-1"));
    }

    @Test
    void configuredBatchSizeIsClampedToTheHardMaximumOfTen() {
        properties.setInventoryBatchSize(50);
        assertThat(properties.effectiveInventoryBatchSize()).isEqualTo(10);

        client.updateInventory(credentials(), items(10), false);
        assertThat(server.requestsTo("PUT", "/partner/v4/inventory/update")).hasSize(1);

        server.reset();
        properties.setInventoryBatchSize(4);
        client.updateInventory(credentials(), items(10), false);
        assertThat(server.requestsTo("PUT", "/partner/v4/inventory/update")).hasSize(3);

        properties.setInventoryBatchSize(0);
        assertThat(properties.effectiveInventoryBatchSize()).isEqualTo(1);
    }

    @Test
    void failingBatchStopsTheRunAndReportsWhichBatch() {
        AtomicInteger calls = new AtomicInteger();
        server.on("PUT /partner/v4/inventory/update", request ->
                calls.incrementAndGet() == 2
                        ? MyntraTestServer.Reply.json(400, "{\"message\":\"bad sku\"}")
                        : MyntraTestServer.Reply.json(200, "{}"));

        assertThatThrownBy(() -> client.updateInventory(credentials(), items(25), false))
                .isInstanceOf(MyntraException.class)
                .hasMessageContaining("batch 2/3")
                .hasMessageContaining("HTTP 400")
                .satisfies(ex -> assertThat(((MyntraException) ex).getStatus()).isEqualTo(422));
        assertThat(server.requestsTo("PUT", "/partner/v4/inventory/update")).hasSize(2);
    }

    @Test
    void searchIsBatchedToo() {
        server.on("POST /partner/v4/inventory/search", 200, "[]");
        List<String> skus = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            skus.add("S" + i);
        }

        assertThat(client.searchInventory(credentials(), skus)).hasSize(2);
        assertThat(MAPPER.readTree(server.requestsTo("POST", "/partner/v4/inventory/search").get(1).body())).hasSize(2);
    }

    @Test
    void unauthorizedResponseTriggersOneRefreshAndRetry() {
        server.on("POST /authorization/refresh_token", request ->
                MyntraTestServer.Reply.json(200, TOKEN_JSON.formatted("access-refreshed", "refresh-refreshed")));
        AtomicInteger inventoryCalls = new AtomicInteger();
        server.on("PUT /partner/v4/inventory/update", request ->
                request.header("access_token").equals("access-refreshed")
                        ? MyntraTestServer.Reply.json(200, "{}")
                        : MyntraTestServer.Reply.json(401, "{\"error\":\"expired\"}"));
        store.put(credentials().withTokens("stale-access", "refresh-old", null));

        client.updateInventory(credentials(), items(1), false);

        List<MyntraTestServer.Recorded> calls = server.requestsTo("PUT", "/partner/v4/inventory/update");
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0).header("access_token")).isEqualTo("stale-access");
        assertThat(calls.get(1).header("access_token")).isEqualTo("access-refreshed");
        var refresh = server.requestsTo("POST", "/authorization/refresh_token").get(0);
        assertThat(refresh.header("refresh_token")).isEqualTo("refresh-old");
        assertThat(refresh.header("secret_key")).isNull();
        assertThat(generated.get()).isZero();
        assertThat(store.get(CONNECTION).refreshToken()).isEqualTo("refresh-refreshed");
    }

    @Test
    void refreshFallsBackToGenerateWhenRefreshTokenIsRejected() {
        server.on("POST /authorization/refresh_token", 401, "{}");
        store.put(credentials().withTokens("stale", "dead-refresh", null));

        MyntraTokenManager.TokenResult result = client.refresh(credentials());

        assertThat(result.success()).isTrue();
        assertThat(server.requestsTo("POST", "/authorization/refresh_token")).hasSize(1);
        assertThat(server.requestsTo("POST", "/authorization/generate_token")).hasSize(1);
        assertThat(store.get(CONNECTION).accessToken()).isEqualTo("access-1");
    }

    @Test
    void expiredStoredTokenIsRenewedBeforeTheCall() {
        store.put(credentials().withTokens("expired", "refresh-old", java.time.Instant.now().minusSeconds(5)));
        server.on("POST /authorization/refresh_token", request ->
                MyntraTestServer.Reply.json(200, TOKEN_JSON.formatted("access-fresh", "refresh-fresh")));

        client.updateInventory(credentials(), items(1), false);

        assertThat(server.requestsTo("PUT", "/partner/v4/inventory/update").get(0).header("access_token"))
                .isEqualTo("access-fresh");
    }

    @Test
    void concurrentCallersShareOneTokenGeneration() throws Exception {
        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                client.updateInventory(credentials(), items(1), false);
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        pool.shutdownNow();

        assertThat(generated.get()).isEqualTo(1);
        assertThat(store.saves.get()).isEqualTo(1);
        assertThat(server.requestsTo("PUT", "/partner/v4/inventory/update")).hasSize(threads);
    }

    @Test
    void concurrentUnauthorizedCallersRefreshOnlyOnce() throws Exception {
        AtomicInteger refreshes = new AtomicInteger();
        server.on("POST /authorization/refresh_token", request -> {
            refreshes.incrementAndGet();
            return MyntraTestServer.Reply.json(200, TOKEN_JSON.formatted("access-new", "refresh-new"));
        });
        server.on("PUT /partner/v4/inventory/update", request ->
                request.header("access_token").equals("access-new")
                        ? MyntraTestServer.Reply.json(200, "{}")
                        : MyntraTestServer.Reply.json(401, "{}"));
        store.put(credentials().withTokens("stale", "refresh-old", null));
        MyntraCredentials stale = credentials();

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                client.updateInventory(stale, items(1), false);
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        pool.shutdownNow();

        assertThat(refreshes.get()).isEqualTo(1);
    }

    @Test
    void simulatorCallsInProductionFailBeforeAnyNetworkOrTokenActivity() {
        MyntraCredentials production = new MyntraCredentials(
                CONNECTION, TENANT, "M", "test-secret", MyntraEnvironment.PRODUCTION, null, null,
                "https://example.com", false, null, null, null, null, null, null, InventoryAvailableMode.ON_HAND, null);
        store.put(production);
        MyntraDtos.Endpoint endpoint = new MyntraDtos.Endpoint("http://cb.example", Map.of(), "POST");

        assertThatThrownBy(() -> client.createMockOrder(
                        production, new MyntraDtos.MockOrderRequest(endpoint, null, List.of("S"), "W", null, null)))
                .hasMessageStartingWith(MyntraException.SIMULATOR_NOT_ALLOWED_IN_PRODUCTION);
        assertThatThrownBy(() -> client.simulatePacketEvent(production, "P1", "shipped", endpoint))
                .hasMessageStartingWith(MyntraException.SIMULATOR_NOT_ALLOWED_IN_PRODUCTION);
        assertThatThrownBy(() -> client.simulateRtoCreate(production, "P1", null))
                .hasMessageStartingWith(MyntraException.SIMULATOR_NOT_ALLOWED_IN_PRODUCTION);

        assertThat(server.requests()).isEmpty();
        assertThat(store.saves.get()).isZero();
    }

    @Test
    void productionConfigurationErrorsSurfaceBeforeAnyToken() {
        MyntraCredentials broken = new MyntraCredentials(
                CONNECTION, TENANT, "M", "test-secret", MyntraEnvironment.PRODUCTION, server.baseUrl(), null, null, false,
                null, null, null, null, null, null, InventoryAvailableMode.ON_HAND, null);
        store.put(broken);

        assertThatThrownBy(() -> client.updateInventory(broken, items(1), false))
                .hasMessageStartingWith(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED);
        assertThat(server.requests()).isEmpty();
    }

    @Test
    void tokenManagerRequiresConnectionContext() {
        MyntraCredentials noContext = new MyntraCredentials(
                null, null, "M", "s", MyntraEnvironment.MOCKIFY, server.baseUrl(), null, null, false, null, null, null,
                null, null, null, InventoryAvailableMode.ON_HAND, null);

        assertThatThrownBy(() -> client.updateInventory(noContext, items(1), false))
                .hasMessageStartingWith(MyntraException.CONNECTION_CONTEXT_MISSING);
    }

    @Test
    void adapterAuthenticateAndPushInventoryReturnGenericResults() {
        String json = MAPPER.writeValueAsString(credentials().toStoredJson(MAPPER).put("connectionId", CONNECTION.toString())
                .put("tenantId", TENANT.toString()));

        AuthResult auth = adapter.authenticate(json);
        assertThat(auth.success()).isTrue();
        assertThat(auth.tokenExpiresAt()).isNotNull();

        OutboundResult pushed = adapter.pushInventory(
                MAPPER.writeValueAsString(MAPPER.readTree(json)),
                List.of(new InventoryUpdate("SKU1", "WH1", 12), new InventoryUpdate("SKU2", "WH1", -5)));
        assertThat(pushed.success()).isTrue();
        var body = MAPPER.readTree(server.requestsTo("PUT", "/partner/v4/inventory/update").get(0).body());
        assertThat(body.get(0).get("quantity").asInt()).isEqualTo(12);
        assertThat(body.get(1).get("quantity").asInt()).isZero(); // negative available clamps to 0
        assertThat(body.get(0).get("store_code").asString()).isEqualTo("WH1");
    }

    @Test
    void adapterReportsRetryableForUpstreamFailuresAndPermanentForRejections() {
        String json = credentials().toStoredJson(MAPPER).put("connectionId", CONNECTION.toString())
                .put("tenantId", TENANT.toString()).toString();
        server.on("PUT /partner/v4/inventory/update", 503, "{}");
        OutboundResult upstream = adapter.pushInventory(json, List.of(new InventoryUpdate("S", "W", 1)));
        assertThat(upstream.success()).isFalse();
        assertThat(upstream.retryable()).isTrue();
        assertThat(upstream.errorCode()).isEqualTo(MyntraException.UPSTREAM_ERROR);

        server.on("PUT /partner/v4/inventory/update", 400, "{}");
        OutboundResult rejected = adapter.pushInventory(json, List.of(new InventoryUpdate("S", "W", 1)));
        assertThat(rejected.success()).isFalse();
        assertThat(rejected.retryable()).isFalse();
        assertThat(rejected.errorCode()).isEqualTo(MyntraException.REQUEST_REJECTED);
    }

    @Test
    void adapterAuthenticateReportsProductionConfigurationProblems() {
        String json = "{\"merchantId\":\"M\",\"secretKey\":\"k\",\"environment\":\"PRODUCTION\",\"baseUrl\":\"http://pretrtest-neo.myntapi.com\"}";

        AuthResult result = adapter.authenticate(json);

        assertThat(result.success()).isFalse();
        assertThat(result.errorCode()).isEqualTo(MyntraException.PRODUCTION_CONFIGURATION_REQUIRED);
    }

    @Test
    void adapterDeclaresOnlyWhatItCanReallyDo() {
        assertThat(adapter.capabilities()).containsExactlyInAnyOrder(
                com.kainazi.one.marketplace.MarketplaceCapability.AUTHENTICATE,
                com.kainazi.one.marketplace.MarketplaceCapability.REFRESH_CREDENTIALS,
                com.kainazi.one.marketplace.MarketplaceCapability.PUSH_INVENTORY,
                com.kainazi.one.marketplace.MarketplaceCapability.WEBHOOK_EVENTS);
        assertThat(adapter.pushFulfillment("{}", null).success()).isFalse();
        assertThat(adapter.pushShipment("{}", null).errorCode()).isEqualTo(MyntraException.CAPABILITY_UNAVAILABLE);
        assertThatThrownBy(() -> adapter.fetchOrderDetail("{}", "1")).hasMessageContaining(MyntraException.MAPPING_BLOCKED);
        assertThatThrownBy(() -> adapter.fetchOrders("{}")).hasMessageContaining(MyntraException.MAPPING_BLOCKED);
        assertThat(adapter.parseWebhook("{\"x\":1}").eventType()).endsWith("_RAW");
    }

    @Test
    void redirectsAreNeverFollowed() {
        server.on("GET /partner/v4/order/SO1", request -> new MyntraTestServer.Reply(302, "text/plain", new byte[0]));
        store.put(credentials().withTokens("tok", "ref", null));

        MyntraResponse response = client.getOrder(credentials(), "SO1");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(server.requests().stream().filter(r -> r.path().equals("/partner/v4/order/SO1"))).hasSize(1);
    }
}
