package com.kainazi.one.warehouse;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class WarehouseFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesWarehousesAndMappingsWithTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session sellerA = register("Warehouse A " + suffix, "owner-a-" + suffix + "@warehouses.test");
        Session sellerB = register("Warehouse B " + suffix, "owner-b-" + suffix + "@warehouses.test");

        mockMvc.perform(get("/api/warehouses")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/warehouses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(warehouseJson("Delhi Main", "DEL-MAIN")))
                .andExpect(status().isUnauthorized());

        MvcResult first = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(warehouseJson("Delhi Main", "DEL-MAIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Delhi Main"))
                .andExpect(jsonPath("$.code").value("DEL-MAIN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.tenantId").value(sellerA.tenantId()))
                .andExpect(jsonPath("$.mappingCount").value(0))
                .andReturn();
        String warehouseId = JsonPath.read(first.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-a-%s@warehouses.test",
                                  "displayName": "Member A",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());
        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-a-%s@warehouses.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(warehouseJson("Mumbai Hub", "MUM-01")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("MUM-01"));

        mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(warehouseJson("Duplicate", "DEL-MAIN")))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(warehouseJson("Other Delhi", "DEL-MAIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("DEL-MAIN"))
                .andExpect(jsonPath("$.tenantId").value(sellerB.tenantId()));

        mockMvc.perform(get("/api/warehouses?q=Delhi").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].code").value("DEL-MAIN"));

        mockMvc.perform(get("/api/warehouses?status=ACTIVE").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));

        mockMvc.perform(put("/api/warehouses/" + warehouseId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(warehouseJson("Delhi Primary", "DEL-MAIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Delhi Primary"));

        mockMvc.perform(patch("/api/warehouses/" + warehouseId + "/status")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"INACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        mockMvc.perform(get("/api/warehouses?status=INACTIVE").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));
        mockMvc.perform(patch("/api/warehouses/" + warehouseId + "/status")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        String myntra = createChannel(sellerA.token(), "MYNTRA", "Myntra Account 1", "MYN-A-1");
        String amazon = createChannel(sellerA.token(), "AMAZON", "Amazon Account 1", "AMZ-A-1");
        String otherChannel = createChannel(sellerB.token(), "MYNTRA", "Other Myntra", "MYN-B-1");

        mockMvc.perform(post("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalWarehouseId":"MN-DEL-001","externalWarehouseName":"Myntra Delhi"}
                                """.formatted(myntra)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.externalWarehouseId").value("MN-DEL-001"));

        mockMvc.perform(post("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalWarehouseId":"AMZ-DEL-001"}
                                """.formatted(amazon)))
                .andExpect(status().isCreated());

        MvcResult second = mockMvc.perform(get("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        String mappingId = JsonPath.read(second.getResponse().getContentAsString(), "$[0].id");

        mockMvc.perform(get("/api/warehouses/" + warehouseId).header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mappingCount").value(2));

        mockMvc.perform(post("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalWarehouseId":"MN-DEL-001"}
                                """.formatted(myntra)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalWarehouseId":"MN-OTHER"}
                                """.formatted(otherChannel)))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/warehouse-mappings/" + mappingId)
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalWarehouseId":"MN-DEL-001","externalWarehouseName":"Delhi WH","status":"INACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.externalWarehouseName").value("Delhi WH"));

        mockMvc.perform(get("/api/warehouses/" + warehouseId).header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/warehouse-mappings/" + mappingId)
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalWarehouseId":"STOLEN","status":"ACTIVE"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/warehouse-mappings/" + mappingId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/warehouses/" + warehouseId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","code":"X","addressLine1":"A","city":"C","state":"S","postalCode":"1","country":"IN"}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/warehouses?page=-1").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isBadRequest());
    }

    private String warehouseJson(String name, String code) {
        return """
                {
                  "name":"%s",
                  "code":"%s",
                  "description":"Primary stock location",
                  "addressLine1":"12 Industrial Road",
                  "addressLine2":"Unit 4",
                  "city":"New Delhi",
                  "state":"Delhi",
                  "postalCode":"110001",
                  "country":"India",
                  "contactPerson":"Ops Lead",
                  "contactPhone":"9999999999"
                }
                """.formatted(name, code);
    }

    private String createChannel(String token, String type, String name, String account) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"%s","displayName":"%s","externalAccountId":"%s"}
                                """.formatted(type, name, account)))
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
