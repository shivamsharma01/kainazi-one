package com.kainazi.one.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.kainazi.one.identity.AccountStatus;
import com.kainazi.one.identity.UserAccount;
import com.kainazi.one.identity.UserRole;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService(new JwtProperties(
            "test-secret-value-that-is-32bytes!",
            Duration.ofMinutes(15),
            Duration.ofDays(7)));

    @Test
    void createsAndParsesAccessTokenClaims() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UserAccount user = new UserAccount(
                userId,
                tenantId,
                "owner@example.com",
                "hash",
                "Owner",
                UserRole.OWNER,
                AccountStatus.ACTIVE,
                Instant.now(),
                Instant.now());

        JwtService.AccessClaims claims = jwtService.parse(jwtService.createAccessToken(user));

        assertEquals(userId, claims.userId());
        assertEquals(tenantId, claims.tenantId());
        assertEquals("OWNER", claims.role());
        assertEquals("owner@example.com", claims.email());
    }

    @Test
    void rejectsTamperedToken() {
        assertThrows(IllegalArgumentException.class, () -> jwtService.parse("not-a-token"));
    }
}
