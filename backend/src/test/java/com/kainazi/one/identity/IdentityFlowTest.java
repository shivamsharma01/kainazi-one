package com.kainazi.one.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
class IdentityFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void registerLoginAndEnforceTenantBoundaries() throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "North Loom",
                                  "displayName": "Asha Owner",
                                  "email": "asha@northloom.test",
                                  "password": "password1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(cookie().httpOnly(RefreshCookies.NAME, true))
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.user.tenantName").value("North Loom"))
                .andExpect(jsonPath("$.user.role").value("OWNER"))
                .andReturn();

        String ownerToken = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");
        String ownerId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.userId");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"asha@northloom.test","password":"password1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("asha@northloom.test"));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantName").value("North Loom"))
                .andExpect(jsonPath("$.displayName").value("Asha Owner"));

        MvcResult memberCreated = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "ravi@northloom.test",
                                  "displayName": "Ravi Member",
                                  "password": "password1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andReturn();

        String memberId = JsonPath.read(memberCreated.getResponse().getContentAsString(), "$.userId");

        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"ravi@northloom.test","password":"password1"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "other@northloom.test",
                                  "displayName": "Other",
                                  "password": "password1"
                                }
                                """))
                .andExpect(status().isForbidden());

        MvcResult otherTenant = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "South Thread",
                                  "displayName": "Neel Owner",
                                  "email": "neel@souththread.test",
                                  "password": "password1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String otherToken = JsonPath.read(otherTenant.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/users/" + ownerId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/" + memberId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/users/" + memberId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ravi@northloom.test"));

        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
