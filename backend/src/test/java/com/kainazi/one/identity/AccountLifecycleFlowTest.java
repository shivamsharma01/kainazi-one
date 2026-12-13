package com.kainazi.one.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AccountLifecycleFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private TenantRepository tenants;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void inactiveUserCannotLoginOrRefreshAndMemberOffboardingRevokesSessions() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult registered = register("Life " + suffix, "owner-life-" + suffix + "@life.test");
        String ownerToken = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");
        String tenantId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.tenantId");

        MvcResult product = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Keep Me\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String productId = JsonPath.read(product.getResponse().getContentAsString(), "$.id");

        MvcResult memberCreated = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-life-%s@life.test",
                                  "displayName": "Member Life",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String memberId = JsonPath.read(memberCreated.getResponse().getContentAsString(), "$.userId");

        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-life-%s@life.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");
        Cookie memberRefresh = memberLogin.getResponse().getCookie(RefreshCookies.NAME);
        assertThat(memberRefresh).isNotNull();

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/users/" + memberId + "/deactivate")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(memberId));

        assertThat(users.findById(UUID.fromString(memberId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.INACTIVE);
        assertThat(refreshTokens.countByUserIdAndRevokedAtIsNull(UUID.fromString(memberId))).isZero();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-life-%s@life.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh").cookie(memberRefresh))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isUnauthorized());

        Integer productCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM products WHERE id = ?", Integer.class, productId);
        assertThat(productCount).isEqualTo(1);

        assertThat(tenants.findById(UUID.fromString(tenantId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.ACTIVE);
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        String ownerId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.userId");
        mockMvc.perform(patch("/api/users/" + ownerId + "/deactivate")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inactiveTenantBlocksLoginRefreshAndAccess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult registered = register("Tenant Life " + suffix, "owner-ten-" + suffix + "@life.test");
        String ownerToken = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");
        Cookie refresh = registered.getResponse().getCookie(RefreshCookies.NAME);
        String tenantId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.tenantId");

        mockMvc.perform(patch("/api/tenants/current/deactivate")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        assertThat(tenants.findById(UUID.fromString(tenantId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.INACTIVE);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"owner-ten-%s@life.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh").cookie(refresh))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void memberCannotDeactivateTenantOrOtherUsers() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult registered = register("Authz " + suffix, "owner-authz-" + suffix + "@life.test");
        String ownerToken = JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken");

        MvcResult memberCreated = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-authz-%s@life.test",
                                  "displayName": "Member Authz",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String memberId = JsonPath.read(memberCreated.getResponse().getContentAsString(), "$.userId");

        MvcResult otherMember = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "other-authz-%s@life.test",
                                  "displayName": "Other Authz",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String otherId = JsonPath.read(otherMember.getResponse().getContentAsString(), "$.userId");

        MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member-authz-%s@life.test","password":"password1"}
                                """.formatted(suffix)))
                .andExpect(status().isOk())
                .andReturn();
        String memberToken = JsonPath.read(memberLogin.getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(patch("/api/tenants/current/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/users/" + otherId + "/deactivate")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        assertThat(users.findById(UUID.fromString(memberId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.ACTIVE);
        assertThat(users.findById(UUID.fromString(otherId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.ACTIVE);
        String tenantId = JsonPath.read(registered.getResponse().getContentAsString(), "$.user.tenantId");
        assertThat(tenants.findById(UUID.fromString(tenantId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void crossTenantOffboardingIsRejected() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        MvcResult a = register("Iso A " + suffix, "owner-a-" + suffix + "@life.test");
        MvcResult b = register("Iso B " + suffix, "owner-b-" + suffix + "@life.test");
        String tokenA = JsonPath.read(a.getResponse().getContentAsString(), "$.accessToken");
        String tokenB = JsonPath.read(b.getResponse().getContentAsString(), "$.accessToken");

        MvcResult memberB = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "member-b-%s@life.test",
                                  "displayName": "Member B",
                                  "password": "password1"
                                }
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        String memberBId = JsonPath.read(memberB.getResponse().getContentAsString(), "$.userId");

        mockMvc.perform(patch("/api/users/" + memberBId + "/deactivate")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        assertThat(users.findById(UUID.fromString(memberBId)).orElseThrow().getStatus())
                .isEqualTo(AccountStatus.ACTIVE);
    }

    private MvcResult register(String company, String email) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "%s",
                                  "displayName": "Owner",
                                  "email": "%s",
                                  "password": "password1"
                                }
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andReturn();
    }
}
