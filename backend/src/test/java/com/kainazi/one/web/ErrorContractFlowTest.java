package com.kainazi.one.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Import(ErrorContractTestSupport.class)
class ErrorContractFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void mapsStatusesAndPreservesErrorContract() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"","displayName":"","email":"bad","password":"short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error").isString())
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andExpect(jsonPath("$.requestId").isString());

        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.error").value("Authentication required"))
                .andExpect(jsonPath("$.requestId").isString());

        MvcResult owner = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Error Co %s",
                                  "displayName": "Owner",
                                  "email": "owner-%s@error.test",
                                  "password": "password1"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String ownerToken = JsonPath.read(owner.getResponse().getContentAsString(), "$.accessToken");
        String ownerId = JsonPath.read(owner.getResponse().getContentAsString(), "$.user.userId");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-%s@error.test",
                                  "displayName": "Member",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());

        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-%s@error.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "other-%s@error.test",
                                  "displayName": "Other",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.error").value("Access denied"));

        MvcResult other = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Other Co %s",
                                  "displayName": "Other Owner",
                                  "email": "other-owner-%s@error.test",
                                  "password": "password1"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String otherToken = JsonPath.read(other.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/users/" + ownerId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Dup Co %s",
                                  "displayName": "Dup",
                                  "email": "owner-%s@error.test",
                                  "password": "password1"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.error").value("An account with that email already exists"));

        mockMvc.perform(get("/api/test/error-contract/boom").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.error", not(containsString("jdbc"))))
                .andExpect(jsonPath("$.error", not(containsString("IllegalStateException"))));

        mockMvc.perform(get("/api/test/error-contract/lock-conflict").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.error").value("The record was updated concurrently; retry the operation"))
                .andExpect(jsonPath("$.error", not(containsString("SalesOrder"))));

        mockMvc.perform(get("/api/test/error-contract/unexpected-rollback")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error").value("An unexpected error occurred"));

        mockMvc.perform(get("/api/test/error-contract/integrity-unknown")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error").value("A data integrity error occurred"))
                .andExpect(jsonPath("$.error", not(containsString("obscure"))));

        mockMvc.perform(post("/api/test/error-contract/nested")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"ok","child":{"label":""}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field", containsString("child")))
                .andExpect(jsonPath("$.fieldErrors[0].message").isString());

        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        MockMultipartFile file =
                new MockMultipartFile("file", "big.xlsx", MediaType.APPLICATION_OCTET_STREAM_VALUE, oversized);
        mockMvc.perform(multipart("/api/test/error-contract/upload")
                        .file(file)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"))
                .andExpect(jsonPath("$.error", containsString("size")));
    }
}
