package com.kainazi.one.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.web.ApiException;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class RefreshTokenConcurrencyFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identity;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private AuthProperties authProperties;

    @Test
    void concurrentRefreshAllowsOneWinnerAndRejectsReuse() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "refresh-" + suffix + "@auth.test";
        Cookie original = registerAndCookie(email, "Refresh Co " + suffix);
        String raw = original.getValue();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Integer>> futures = new ArrayList<>();
        futures.add(pool.submit(() -> rotateStatus(raw, ready, go)));
        futures.add(pool.submit(() -> rotateStatus(raw, ready, go)));
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        go.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        assertEquals(1, statuses.stream().filter(s -> s == 200).count());
        assertEquals(1, statuses.stream().filter(s -> s == 401).count());

        // Old token cannot mint another session.
        try {
            identity.refresh(raw);
            throw new AssertionError("expected reuse rejection");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        // Fresh login → rotate → winner replacement works; old cookie does not.
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password1"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(cookie().exists(RefreshCookies.NAME))
                .andReturn();
        Cookie loginCookie = login.getResponse().getCookie(RefreshCookies.NAME);

        IdentityService.IssuedSession rotated = identity.refresh(loginCookie.getValue());
        assertNotEquals(loginCookie.getValue(), rotated.refreshToken());

        IdentityService.IssuedSession again = identity.refresh(rotated.refreshToken());
        assertNotEquals(rotated.refreshToken(), again.refreshToken());

        try {
            identity.refresh(loginCookie.getValue());
            throw new AssertionError("expected old token rejection");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }

    @Test
    void expiredAndRevokedTokensCannotRefresh() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "expire-" + suffix + "@auth.test";
        Cookie cookie = registerAndCookie(email, "Expire Co " + suffix);

        mockMvc.perform(post("/api/auth/logout").cookie(cookie)).andExpect(status().isNoContent());
        try {
            identity.refresh(cookie.getValue());
            throw new AssertionError("expected 401");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        try {
            identity.refresh(null);
            throw new AssertionError("expected 401");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
    }

    @Test
    void familyReuseRevokesOnlyThatFamilyAfterGrace() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "family-" + suffix + "@auth.test";
        Cookie first = registerAndCookie(email, "Family Co " + suffix);

        IdentityService.IssuedSession rotated = identity.refresh(first.getValue());
        String second = rotated.refreshToken();

        try {
            identity.refresh(first.getValue());
            throw new AssertionError("expected 401");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        Duration grace = authProperties.refreshReuseFamilyRevokeAfter();
        Thread.sleep(grace.toMillis() + 250);

        try {
            identity.refresh(first.getValue());
            throw new AssertionError("expected 401");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }
        try {
            identity.refresh(second);
            throw new AssertionError("expected family revoked");
        } catch (ApiException ex) {
            assertEquals(401, ex.getStatus());
        }

        MvcResult otherLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"password1"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        Cookie other = otherLogin.getResponse().getCookie(RefreshCookies.NAME);
        identity.refresh(other.getValue());
        assertTrue(refreshTokens.count() >= 1);
    }

    private int rotateStatus(String rawToken, CountDownLatch ready, CountDownLatch go) throws Exception {
        ready.countDown();
        go.await(30, TimeUnit.SECONDS);
        try {
            identity.refresh(rawToken);
            return 200;
        } catch (ApiException ex) {
            return ex.getStatus();
        }
    }

    private Cookie registerAndCookie(String email, String company) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName":"%s",
                                  "displayName":"Owner",
                                  "email":"%s",
                                  "password":"password1"
                                }
                                """.formatted(company, email)))
                .andExpect(status().isCreated())
                .andExpect(cookie().httpOnly(RefreshCookies.NAME, true))
                .andExpect(cookie().path(RefreshCookies.NAME, RefreshCookies.PATH))
                .andExpect(cookie().secure(RefreshCookies.NAME, false))
                .andExpect(jsonPath("$.accessToken").isString())
                .andReturn();
        return registered.getResponse().getCookie(RefreshCookies.NAME);
    }
}
