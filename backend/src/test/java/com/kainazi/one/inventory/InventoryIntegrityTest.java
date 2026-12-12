package com.kainazi.one.inventory;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class InventoryIntegrityTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void manualReceiptsRemainRepeatableWhileWriteOffIsIdempotentAndOverflowRejected() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Inv Int %s",
                                  "displayName": "Owner",
                                  "email": "owner-iint-%s@inv.test",
                                  "password": "password1"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String token = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");

        MvcResult product = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Widget\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String productId = JsonPath.read(product.getResponse().getContentAsString(), "$.id");
        MvcResult sku = mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerSkuCode\":\"INV-%s\"}".formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String skuId = JsonPath.read(sku.getResponse().getContentAsString(), "$.id");
        MvcResult wh = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"WH","code":"INV-%s","addressLine1":"1 Road",
                                  "city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String warehouseId = JsonPath.read(wh.getResponse().getContentAsString(), "$.id");

        // Legitimate repeated manual receipts with the same reference are allowed.
        String body = """
                {"skuId":"%s","warehouseId":"%s","quantity":5,"referenceId":"po-1","reason":"PO"}
                """.formatted(skuId, warehouseId);
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10));
        mockMvc.perform(get("/api/inventory/movements?skuId=" + skuId + "&referenceId=po-1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.items", hasSize(2)));

        // Overflow / max quantity
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(skuId, warehouseId, InventoryService.MAX_QUANTITY + 1)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/inventory/write-off")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skuId":"%s","warehouseId":"%s","quantity":3,
                                  "referenceId":"wo-%s","reason":"Damaged write-off"
                                }
                                """.formatted(skuId, warehouseId, suffix)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/inventory/write-off")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skuId":"%s","warehouseId":"%s","quantity":3,
                                  "referenceId":"wo-%s","reason":"Damaged write-off"
                                }
                                """.formatted(skuId, warehouseId, suffix)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/inventory/balances?skuId=" + skuId).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(7));
        mockMvc.perform(get("/api/inventory/movements?skuId=" + skuId + "&movementType=WRITE_OFF")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.items", hasSize(1)));
    }
}
