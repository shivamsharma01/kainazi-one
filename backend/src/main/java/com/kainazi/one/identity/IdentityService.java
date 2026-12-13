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
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class IdentityService {

    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final AuthProperties authProperties;
    private final LoginAttemptGuard loginAttempts;
    private final RefreshTokenFamilyService tokenFamilies;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    public IdentityService(
            TenantRepository tenants,
            UserAccountRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties,
            AuthProperties authProperties,
            LoginAttemptGuard loginAttempts,
            RefreshTokenFamilyService tokenFamilies,
            PlatformTransactionManager transactionManager) {
        this.tenants = tenants;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.authProperties = authProperties;
        this.loginAttempts = loginAttempts;
        this.tokenFamilies = tokenFamilies;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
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
        return issueSession(owner, tenant, UUID.randomUUID());
    }

    @Transactional
    public IssuedSession login(AuthDtos.LoginRequest request) {
        String email = normalizeEmail(request.email());
        loginAttempts.assertAllowed(email);
        Optional<UserAccount> found = users.findByEmail(email);
        if (found.isEmpty()) {
            loginAttempts.recordFailure(email);
            throw new ApiException(401, "Invalid email or password");
        }
        UserAccount user = found.get();
        if (user.getStatus() != AccountStatus.ACTIVE
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttempts.recordFailure(email);
            throw new ApiException(401, "Invalid email or password");
        }
        Tenant tenant = tenants.findById(user.getTenantId()).orElse(null);
        if (tenant == null || tenant.getStatus() != AccountStatus.ACTIVE) {
            loginAttempts.recordFailure(email);
            throw new ApiException(401, "Invalid email or password");
        }
        loginAttempts.clear(email);
        return issueSession(user, tenant, UUID.randomUUID());
    }

    /**
     * Rotates the refresh token atomically. Concurrent callers presenting the same token cannot
     * both mint a valid replacement: {@code claimActiveForRotation} updates at most one row.
     *
     * <p>Reuse policy: presenting a previously rotated (revoked, still within expiry) token after
     * {@code kainazi.auth.refresh-reuse-family-revoke-after} revokes the entire token family for
     * that session chain. Unrelated users and other families are untouched.
     */
    public IssuedSession refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(401, "Refresh token is missing");
        }
        String tokenHash = hash(rawToken);
        IssuedSession rotated = transactionTemplate.execute(status -> tryClaimAndRotate(tokenHash));
        if (rotated != null) {
            return rotated;
        }
        rejectFailedClaim(tokenHash);
        throw new ApiException(401, "Refresh token is invalid");
    }

    private IssuedSession tryClaimAndRotate(String tokenHash) {
        Instant now = Instant.now();
        if (refreshTokens.claimActiveForRotation(tokenHash, now) != 1) {
            return null;
        }
        RefreshToken stored = refreshTokens
                .findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        UserAccount user = users.findById(stored.getUserId())
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        Tenant tenant = tenants.findById(user.getTenantId())
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        if (user.getStatus() != AccountStatus.ACTIVE || tenant.getStatus() != AccountStatus.ACTIVE) {
            tokenFamilies.revokeFamilyNow(stored.getFamilyId());
            throw new ApiException(401, "Refresh token is invalid");
        }
        return issueSession(user, tenant, stored.getFamilyId());
    }

    private void rejectFailedClaim(String tokenHash) {
        Instant now = Instant.now();
        RefreshToken existing = refreshTokens
                .findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(401, "Refresh token is invalid"));
        if (existing.getExpiresAt().isBefore(now) || existing.getExpiresAt().equals(now)) {
            throw new ApiException(401, "Refresh token is invalid");
        }
        if (existing.getRevokedAt() != null) {
            Instant revokeFamilyAfter = existing.getRevokedAt().plus(authProperties.refreshReuseFamilyRevokeAfter());
            if (!now.isBefore(revokeFamilyAfter)) {
                tokenFamilies.revokeFamilyNow(existing.getFamilyId());
            }
        }
        throw new ApiException(401, "Refresh token is invalid");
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

    /**
     * OWNER offboards a MEMBER in the same tenant. Revokes all refresh tokens for that user.
     * Does not delete historical business data.
     */
    @Transactional
    public AuthDtos.MemberResponse deactivateMember(UUID userId) {
        TenantContext.TenantPrincipal principal = TenantContext.require();
        if (principal.userId().equals(userId)) {
            throw new ApiException(400, "Cannot deactivate your own account");
        }
        UserAccount target = users.findByIdAndTenantId(userId, principal.tenantId())
                .orElseThrow(() -> new ApiException(404, "User not found"));
        if (target.getRole() == UserRole.OWNER) {
            throw new ApiException(400, "Cannot deactivate an OWNER account");
        }
        if (target.getStatus() == AccountStatus.INACTIVE) {
            return new AuthDtos.MemberResponse(
                    target.getId(),
                    target.getEmail(),
                    target.getDisplayName(),
                    target.getRole().name(),
                    target.getTenantId());
        }
        Instant now = Instant.now();
        target.deactivate(now);
        users.save(target);
        refreshTokens.revokeAllForUser(target.getId(), now);
        return new AuthDtos.MemberResponse(
                target.getId(),
                target.getEmail(),
                target.getDisplayName(),
                target.getRole().name(),
                target.getTenantId());
    }

    /**
     * OWNER deactivates the current tenant. All member sessions are revoked. Business data is retained.
     */
    @Transactional
    public void deactivateCurrentTenant() {
        TenantContext.TenantPrincipal principal = TenantContext.require();
        Tenant tenant = tenants.findById(principal.tenantId())
                .orElseThrow(() -> new ApiException(404, "Company not found"));
        if (tenant.getStatus() == AccountStatus.INACTIVE) {
            return;
        }
        Instant now = Instant.now();
        tenant.deactivate(now);
        tenants.save(tenant);
        refreshTokens.revokeAllForTenant(tenant.getId(), now);
    }

    private IssuedSession issueSession(UserAccount user, Tenant tenant, UUID familyId) {
        String rawRefresh = newRefreshToken();
        Instant now = Instant.now();
        refreshTokens.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                familyId,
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
            throw new ApiException(400, PasswordRules.validationMessage());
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
