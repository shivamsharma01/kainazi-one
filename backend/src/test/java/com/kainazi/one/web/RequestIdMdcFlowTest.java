package com.kainazi.one.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Import(RequestIdMdcFlowTest.MdcProbeController.class)
class RequestIdMdcFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestGetsRequestIdAndClearsMdc() throws Exception {
        assertThat(MDC.get(RequestIdFilter.MDC_REQUEST_ID)).isNull();

        mockMvc.perform(get("/api/me").header("X-Request-Id", "client-req-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Request-Id", "client-req-1"))
                .andExpect(jsonPathRequestIdPresent());

        assertThat(MDC.get(RequestIdFilter.MDC_REQUEST_ID)).isNull();
        assertThat(MDC.get(RequestIdFilter.MDC_TENANT_ID)).isNull();
        assertThat(MDC.get(RequestIdFilter.MDC_USER_ID)).isNull();
    }

    @Test
    void authenticatedRequestPutsTenantAndUserInMdcDuringRequest() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "MDC Co %s",
                                  "displayName": "Owner",
                                  "email": "mdc-%s@error.test",
                                  "password": "password1"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String token = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");
        String tenantId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.tenantId");
        String userId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.userId");

        MvcResult result = mockMvc.perform(get("/api/test/mdc/probe").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(body, "$.requestId")).isNotBlank();
        assertThat(JsonPath.<String>read(body, "$.tenantId")).isEqualTo(tenantId);
        assertThat(JsonPath.<String>read(body, "$.userId")).isEqualTo(userId);
        assertThat(MDC.get(RequestIdFilter.MDC_REQUEST_ID)).isNull();
        assertThat(MDC.get(RequestIdFilter.MDC_TENANT_ID)).isNull();
        assertThat(MDC.get(RequestIdFilter.MDC_USER_ID)).isNull();
    }

    private static org.springframework.test.web.servlet.ResultMatcher jsonPathRequestIdPresent() {
        return org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.requestId")
                .value("client-req-1");
    }

    @RestController
    @RequestMapping("/api/test/mdc")
    static class MdcProbeController {
        @GetMapping("/probe")
        public Map<String, String> probe() {
            Map<String, String> out = new LinkedHashMap<>();
            out.put("requestId", MDC.get(RequestIdFilter.MDC_REQUEST_ID));
            out.put("tenantId", MDC.get(RequestIdFilter.MDC_TENANT_ID));
            out.put("userId", MDC.get(RequestIdFilter.MDC_USER_ID));
            return out;
        }
    }
}
