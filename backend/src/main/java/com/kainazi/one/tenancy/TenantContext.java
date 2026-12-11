package com.kainazi.one.tenancy;

import java.util.UUID;

public final class TenantContext {

    private static final ThreadLocal<TenantPrincipal> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(TenantPrincipal principal) {
        CURRENT.set(principal);
    }

    public static TenantPrincipal require() {
        TenantPrincipal principal = CURRENT.get();
        if (principal == null) {
            throw new IllegalStateException("No authenticated tenant is bound to this request");
        }
        return principal;
    }

    public static UUID tenantId() {
        return require().tenantId();
    }

    public static UUID userId() {
        return require().userId();
    }

    public static void clear() {
        CURRENT.remove();
    }

    public record TenantPrincipal(UUID userId, UUID tenantId, String role, String email) {
    }
}
