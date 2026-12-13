package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
 * Callback authentication, capture, dedupe and unsupported classification against a local Mockify
 * stand-in. This is not production Myntra callback validation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MyntraCallbackInboundFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    private MyntraTestServer myntra;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MyntraProperties myntraProperties;

    @BeforeEach
    void startFakeMyntra() {
        myntra = new MyntraTestServer();
        myntra.on(
                "POST /authorization/generate_token",
                request -> MyntraTestServer.Reply.json(
                        200, "{\"access_token\":\"acc-x\",\"refresh_token\":\"ref-x\",\"expires_in\":3600}"));
    }

    @AfterEach
    void stopFakeMyntra() {
        myntra.close();
    }

    @Test
    void callbackAuthCaptureDedupeAndUnsupportedClassification() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Cb A " + suffix, "owner-cb-" + suffix + "@myn.test");
        Session other = register("Cb B " + suffix, "owner-cb-b-" + suffix + "@myn.test");
        String connectionId = createMyntra(seller, suffix, "cb-secret-" + suffix);

        mockMvc.perform(get("/api/marketplace/myntra/connections/" + connectionId + "/credentials")
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.callbackApiKey").doesNotExist())
                .andExpect(jsonPath("$.callbackApiKeyConfigured").value(true))
                .andExpect(jsonPath("$.secretKey").doesNotExist());

        String path = "/api/marketplace/myntra/callbacks/" + connectionId;
        String body = "{\"unverified\":\"schema\",\"orderId\":\"SO-GUESSED\"}";

        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path)
                        .header("x-api-key", "wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        MvcResult captured = mockMvc.perform(post(path)
                        .header("x-api-key", "cb-secret-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andReturn();
        String eventId = JsonPath.read(captured.getResponse().getContentAsString(), "$.eventId");
        assertThat(captured.getResponse().getContentAsString()).doesNotContain("cb-secret");

        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(eventId))
                .andExpect(jsonPath("$.items[0].eventType").value("MYNTRA_CALLBACK_RAW"))
                .andExpect(jsonPath("$.items[0].processingStatus").value("IGNORED"))
                .andExpect(jsonPath("$.items[0].replayEligible").value(false))
                .andExpect(jsonPath("$.items[0].processingError", containsString("verified callback schema")));

        mockMvc.perform(post(path)
                        .header("x-api-key", "cb-secret-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE"))
                .andExpect(jsonPath("$.eventId").value(eventId));
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(1)));

        mockMvc.perform(get("/api/marketplace/myntra/callbacks/" + eventId + "/raw")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(content().string(body));
        mockMvc.perform(get("/api/marketplace/myntra/callbacks/" + eventId + "/raw")
                        .header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/marketplace/inbound-events/" + eventId).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay")
                        .header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/marketplace/inbound-events/" + eventId + "/replay")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", containsString("Raw captured")));

        mockMvc.perform(get("/api/orders?source=CHANNEL").header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(0)));

        byte[] oversized = new byte[myntraProperties.getMaxCallbackBytes() + 1];
        mockMvc.perform(post(path)
                        .header("x-api-key", "cb-secret-" + suffix)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized))
                .andExpect(status().isPayloadTooLarge());
        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    void concurrentDuplicateCallbackBodiesShareOneEvent() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Cb C " + suffix, "owner-cb-c-" + suffix + "@myn.test");
        String connectionId = createMyntra(seller, suffix, "cb-conc-" + suffix);
        String path = "/api/marketplace/myntra/callbacks/" + connectionId;
        byte[] body = "{\"same\":\"payload\"}".getBytes(StandardCharsets.UTF_8);

        int workers = 8;
        CountDownLatch ready = new CountDownLatch(workers);
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < workers; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    ready.await();
                    return mockMvc.perform(post(path)
                                    .header("x-api-key", "cb-conc-" + suffix)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                }));
            }
            for (Future<Integer> future : futures) {
                assertThat(future.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }

        mockMvc.perform(get("/api/marketplace/inbound-events?channelConnectionId=" + connectionId)
                        .header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].processingStatus").value("IGNORED"));
    }

    private String createMyntra(Session seller, String suffix, String callbackKey) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/channels")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"Cb %s","externalAccountId":"CB-%s"}
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + id + "/status")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/marketplace/myntra/connections/" + id + "/credentials")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "merchantId":"TEST-MERCHANT","secretKey":"test-secret-%s",
                                  "environment":"MOCKIFY","baseUrl":"%s","callbackApiKey":"%s"
                                }
                                """.formatted(suffix, myntra.baseUrl(), callbackKey)))
                .andExpect(status().isOk());
        return id;
    }

    private static String bearer(Session session) {
        return "Bearer " + session.token();
    }

    private Session register(String company, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"%s","displayName":"Owner","email":"%s","password":"password1"}
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(JsonPath.read(body, "$.accessToken"));
    }

    private record Session(String token) {}
}
