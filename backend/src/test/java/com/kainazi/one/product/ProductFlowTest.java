package com.kainazi.one.product;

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
class ProductFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesProductsSkusAndMappingsWithTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session sellerA = register("Catalog A " + suffix, "owner-a-" + suffix + "@products.test");
        Session sellerB = register("Catalog B " + suffix, "owner-b-" + suffix + "@products.test");

        mockMvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Black Cotton T-shirt"}
                                """))
                .andExpect(status().isUnauthorized());

        MvcResult created = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Black Cotton T-shirt","description":"Soft cotton","brand":"North","tenantId":"%s"}
                                """.formatted(sellerB.tenantId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Black Cotton T-shirt"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.tenantId").value(sellerA.tenantId()))
                .andReturn();
        String productId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-a-%s@products.test",
                                  "displayName": "Member A",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated());
        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-a-%s@products.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Member Product"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Member Product"));

        mockMvc.perform(get("/api/products?q=Black").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Black Cotton T-shirt"));

        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Black Cotton Tee","description":"Updated","brand":"North"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Black Cotton Tee"));

        String smallId = createSku(sellerA.token(), productId, "TSHIRT-BLK-S", "Size: S");
        String mediumId = createSku(sellerA.token(), productId, "TSHIRT-BLK-M", "Size: M");
        createSku(memberToken, productId, "TSHIRT-BLK-L", "Size: L");

        mockMvc.perform(get("/api/products/" + productId + "/skus").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerSkuCode":"TSHIRT-BLK-M"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/skus?q=TSHIRT-BLK-M").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(mediumId));

        mockMvc.perform(put("/api/skus/" + smallId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerSkuCode":"TSHIRT-BLK-S","barcode":"8901","variantAttributes":"Size: S"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.barcode").value("8901"));

        MvcResult otherProduct = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Other Seller Shirt"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String otherProductId = JsonPath.read(otherProduct.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/products/" + otherProductId + "/skus")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerSkuCode":"STOLEN-SKU"}
                                """))
                .andExpect(status().isNotFound());

        String myntraOne = createChannel(sellerA.token(), "MYNTRA", "Myntra Account 1", "MYN-A-1");
        String myntraTwo = createChannel(sellerA.token(), "MYNTRA", "Myntra Account 2", "MYN-A-2");
        String amazon = createChannel(sellerA.token(), "AMAZON", "Amazon Account 1", "AMZ-A-1");
        String otherChannel = createChannel(sellerB.token(), "MYNTRA", "Other Myntra", "MYN-B-1");

        mockMvc.perform(patch("/api/channels/" + amazon + "/status")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"ACTIVE"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/skus/" + mediumId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalProductId":"MN-PROD","externalSkuId":"MN-12345"}
                                """.formatted(myntraOne)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.externalSkuId").value("MN-12345"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(post("/api/skus/" + mediumId + "/mappings")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalSkuId":"AMZ-98765"}
                                """.formatted(amazon)))
                .andExpect(status().isCreated());

        MvcResult secondMyntra = mockMvc.perform(post("/api/skus/" + mediumId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalSkuId":"MN-67890"}
                                """.formatted(myntraTwo)))
                .andExpect(status().isCreated())
                .andReturn();
        String mappingId = JsonPath.read(secondMyntra.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/skus/" + mediumId + "/mappings").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(post("/api/skus/" + mediumId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalSkuId":"MN-12345"}
                                """.formatted(myntraOne)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/skus/" + mediumId + "/mappings")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelConnectionId":"%s","externalSkuId":"MN-OTHER"}
                                """.formatted(otherChannel)))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/sku-mappings/" + mappingId)
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"externalProductId":"MN-PROD-2","externalSkuId":"MN-67890","status":"INACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.externalProductId").value("MN-PROD-2"));

        mockMvc.perform(get("/api/products/" + productId).header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", "Bearer " + sellerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Stolen"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/skus/" + mediumId).header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/skus/" + mediumId + "/mappings").header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/products").header("Authorization", "Bearer " + sellerB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1));

        mockMvc.perform(patch("/api/skus/" + smallId + "/archive").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        mockMvc.perform(patch("/api/products/" + productId + "/archive")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
        mockMvc.perform(get("/api/products/" + productId).header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        mockMvc.perform(delete("/api/sku-mappings/" + mappingId).header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/skus/" + mediumId + "/mappings").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":""}
                                """))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/products?page=-1").header("Authorization", "Bearer " + sellerA.token()))
                .andExpect(status().isBadRequest());
    }

    private String createSku(String token, String productId, String code, String variant) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerSkuCode":"%s","variantAttributes":"%s"}
                                """.formatted(code, variant)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createChannel(String token, String type, String name, String account) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"%s","displayName":"%s","externalAccountId":"%s"}
                                """.formatted(type, name, account)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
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
