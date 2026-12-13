package com.kainazi.one.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PasswordByteLimitFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserAccountRepository users;

    @Test
    void registrationRejectsOverlongUtf8PasswordsAndAcceptsBoundary() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String overBytes = "あ".repeat(25); // 75 bytes, 25 chars
        assertThat(overBytes.getBytes(StandardCharsets.UTF_8).length).isGreaterThan(72);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Pw Over %s",
                                  "displayName": "Owner",
                                  "email": "over-%s@pw.test",
                                  "password": "%s"
                                }
                                """.formatted(suffix, suffix, overBytes)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(PasswordRules.validationMessage()));

        String okMultibyte = "パスワード12ab"; // under 72 bytes
        assertThat(okMultibyte.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(72);
        assertThat(okMultibyte.getBytes(StandardCharsets.UTF_8).length).isGreaterThanOrEqualTo(8);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Pw Ok %s",
                                  "displayName": "Owner",
                                  "email": "ok-%s@pw.test",
                                  "password": "%s"
                                }
                                """.formatted(suffix, suffix, okMultibyte)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"ok-%s@pw.test","password":"%s"}
                                """.formatted(suffix, okMultibyte)))
                .andExpect(status().isOk());
    }

    @Test
    void memberCreateUsesSameBytePolicyAndExistingHashesStillAuthenticate() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "Pw Hash %s",
                                  "displayName": "Owner",
                                  "email": "hash-%s@pw.test",
                                  "password": "password1"
                                }
                                """.formatted(suffix, suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String ownerToken = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");
        String ownerId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.userId");

        String storedHash = users.findById(UUID.fromString(ownerId)).orElseThrow().getPasswordHash();
        assertThat(passwordEncoder.matches("password1", storedHash)).isTrue();

        String overBytes = "あ".repeat(25);
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-over-%s@pw.test",
                                  "displayName": "Member",
                                  "password": "%s"
                                }
                                """.formatted(suffix, overBytes)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(PasswordRules.validationMessage()));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"hash-%s@pw.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk());
    }
}
