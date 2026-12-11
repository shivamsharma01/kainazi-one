package com.kainazi.one.identity;

import com.kainazi.one.security.JwtProperties;
import com.kainazi.one.security.JwtService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {

    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public IdentityService(
            TenantRepository tenants,
            UserAccountRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties) {
        this.tenants = tenants;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public IssuedSession register(AuthDtos.RegisterRequest request) {
        requireAcceptablePassword(request.password());
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ApiException(409, "An account with that email already exists");
        }
        Instant now = Instant.now();
        String slug = Slugs.unique(Slugs.fromName(request.companyName()), tenants::existsBySlug);
        Tenant tenant = tenants.save(new Tenant(
                UUID.randomUUID(),
                request.companyName().trim(),
                slug,
                AccountStatus.ACTIVE,
                now,
                now));
        UserAccount owner = users.save(new UserAccount(
                UUID.randomUUID(),
                tenant.getId(),
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim(),
                UserRole.OWNER,
                AccountStatus.ACTIVE,
                now,
                now));
        return issueSession(owner, tenant);
    }

    @Transactional
    public IssuedSession login(AuthDtos.LoginRequest request) {
        UserAccount user = users.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(() -> new ApiException(401, "Invalid email or password"));
        if (user.getStatus() != AccountStatus.ACTIVE
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(401, "Invalid email or password");
        }
        Tenant tenant = tenants.findById(user.getTenantId())
                .orElseThrow(() -> new ApiException(401, "Invalid email or password"));
        return issueSession(user, tenant);
    }

    @Transactional
    public IssuedSession refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(401, "Refresh token is missing");
        }
        RefreshToken stored = refreshTokens.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        Instant now = Instant.now();
        if (stored.getRevokedAt() != null || stored.getExpiresAt().isBefore(now)) {
            throw new ApiException(401, "Refresh token is invalid");
        }
        stored.revoke(now);
        refreshTokens.save(stored);
        UserAccount user = users.findById(stored.getUserId())
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        Tenant tenant = tenants.findById(user.getTenantId())
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        return issueSession(user, tenant);
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.revoke(Instant.now());
                refreshTokens.save(token);
            }
        });
    }

    @Transactional(readOnly = true)
    public AuthDtos.CurrentUserResponse currentUser() {
        TenantContext.TenantPrincipal principal = TenantContext.require();
        UserAccount user = users.findByIdAndTenantId(principal.userId(), principal.tenantId())
                .orElseThrow(() -> new ApiException(404, "User not found"));
        Tenant tenant = tenants.findById(principal.tenantId())
                .orElseThrow(() -> new ApiException(404, "Company not found"));
        return toCurrentUser(user, tenant);
    }

    @Transactional
    public AuthDtos.MemberResponse createMember(AuthDtos.CreateMemberRequest request) {
        requireAcceptablePassword(request.password());
        TenantContext.TenantPrincipal principal = TenantContext.require();
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ApiException(409, "An account with that email already exists");
        }
        Instant now = Instant.now();
        UserAccount member = users.save(new UserAccount(
                UUID.randomUUID(),
                principal.tenantId(),
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim(),
                UserRole.MEMBER,
                AccountStatus.ACTIVE,
                now,
                now));
        return new AuthDtos.MemberResponse(
                member.getId(), member.getEmail(), member.getDisplayName(), member.getRole().name(), member.getTenantId());
    }

    @Transactional(readOnly = true)
    public AuthDtos.MemberResponse getUser(UUID id) {
        UserAccount user = users.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "User not found"));
        return new AuthDtos.MemberResponse(
                user.getId(), user.getEmail(), user.getDisplayName(), user.getRole().name(), user.getTenantId());
    }

    private IssuedSession issueSession(UserAccount user, Tenant tenant) {
        String rawRefresh = newRefreshToken();
        Instant now = Instant.now();
        refreshTokens.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                hash(rawRefresh),
                now.plus(jwtProperties.refreshTokenTtl()),
                now));
        AuthDtos.TokenResponse body = new AuthDtos.TokenResponse(
                jwtService.createAccessToken(user),
                "Bearer",
                jwtService.accessTokenSeconds(),
                toCurrentUser(user, tenant));
        return new IssuedSession(body, rawRefresh);
    }

    private AuthDtos.CurrentUserResponse toCurrentUser(UserAccount user, Tenant tenant) {
        return new AuthDtos.CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole().name(),
                tenant.getId(),
                tenant.getName(),
                tenant.getSlug());
    }

    private void requireAcceptablePassword(String password) {
        if (!PasswordRules.isAcceptable(password)) {
            throw new ApiException(400, "Password must be between 8 and 72 characters");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required", ex);
        }
    }

    public record IssuedSession(AuthDtos.TokenResponse body, String refreshToken) {
    }
}
