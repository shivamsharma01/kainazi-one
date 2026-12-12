package com.kainazi.one.security;

import com.kainazi.one.identity.UserAccount;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final JwtProperties properties;
    private final byte[] secret;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        // Length/blank checks also run in SecuritySecretsValidator; keep a fail-closed guard here.
        if (properties.secret() == null || properties.secret().isBlank()) {
            throw new IllegalStateException("kainazi.jwt.secret is required");
        }
        if (properties.secret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("kainazi.jwt.secret must be at least 32 bytes");
        }
        this.secret = properties.secret().getBytes(StandardCharsets.UTF_8);
    }

    public String createAccessToken(UserAccount user) {
        Instant now = Instant.now();
        Instant expires = now.plus(properties.accessTokenTtl());
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getId().toString())
                .claim("tenantId", user.getTenantId().toString())
                .claim("role", user.getRole().name())
                .claim("email", user.getEmail())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expires))
                .build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Unable to sign access token", ex);
        }
    }

    public AccessClaims parse(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!jwt.verify(new MACVerifier(secret))) {
                throw new IllegalArgumentException("Invalid access token");
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expiration = claims.getExpirationTime();
            if (expiration == null || expiration.toInstant().isBefore(Instant.now())) {
                throw new IllegalArgumentException("Access token expired");
            }
            return new AccessClaims(
                    UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.getStringClaim("tenantId")),
                    claims.getStringClaim("role"),
                    claims.getStringClaim("email"));
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid access token", ex);
        }
    }

    public long accessTokenSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }

    public record AccessClaims(UUID userId, UUID tenantId, String role, String email) {
    }
}
