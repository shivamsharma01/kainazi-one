package com.kainazi.one.channel;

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
class ChannelFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesChannelConnectionsWithTenantAndRoleIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session sellerA = register("Seller A " + suffix, "owner-a-" + suffix + "@channels.test");
        Session sellerB = register("Seller B " + suffix, "owner-b-" + suffix + "@channels.test");

        mockMvc.perform(get("/api/channels")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/channels")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"Myntra Account 1"}
                                """))
                .andExpect(status().isUnauthorized());

        MvcResult first = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"Myntra Account 1","externalAccountId":"MYN-A-1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channelType").value("MYNTRA"))
                .andExpect(jsonPath("$.displayName").value("Myntra Account 1"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.tenantId").value(sellerA.tenantId()))
                .andReturn();
        String firstId = JsonPath.read(first.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"Myntra Account 2","externalAccountId":"MYN-A-2"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayName").value("Myntra Account 2"));

        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"AMAZON","displayName":"Amazon Account 1","externalAccountId":"AMZ-A-1"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":"Duplicate","externalAccountId":"MYN-A-1"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/channels").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.items.length()").value(3));

        mockMvc.perform(get("/api/channels/" + firstId).header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalAccountId").value("MYN-A-1"));

        mockMvc.perform(put("/api/channels/" + firstId)
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Myntra Primary","externalAccountId":"MYN-A-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Myntra Primary"));

        mockMvc.perform(patch("/api/channels/" + firstId + "/status")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(patch("/api/channels/" + firstId + "/status")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"INACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-a-%s@channels.test",
                                  "displayName": "Member A",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());

        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-a-%s@channels.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/channels").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(3));
        mockMvc.perform(get("/api/channels/" + firstId).header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Myntra Primary"));

        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"FLIPKART","displayName":"Flipkart Account 1"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/channels/" + firstId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Changed by member"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/channels/" + firstId + "/status")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/channels/" + firstId).header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/channels/" + firstId)
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Stolen"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/channels/" + firstId + "/status")
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/channels").header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"SHOPIFY","displayName":"Unsupported"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"MYNTRA","displayName":""}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/channels?page=-1").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/channels/" + firstId + "/status")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ERROR"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/channels/not-a-uuid").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isBadRequest());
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
