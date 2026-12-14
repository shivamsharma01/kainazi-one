package com.kainazi.one.security;

import com.kainazi.one.identity.AccountStatus;
import com.kainazi.one.identity.Tenant;
import com.kainazi.one.identity.TenantRepository;
import com.kainazi.one.identity.UserAccount;
import com.kainazi.one.identity.UserAccountRepository;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.RequestIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserAccountRepository users;
    private final TenantRepository tenants;

    public JwtAuthenticationFilter(
            JwtService jwtService, UserAccountRepository users, TenantRepository tenants) {
        this.jwtService = jwtService;
        this.users = users;
        this.tenants = tenants;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    JwtService.AccessClaims claims = jwtService.parse(header.substring(7));
                    if (isActivePrincipal(claims)) {
                        TenantContext.set(new TenantContext.TenantPrincipal(
                                claims.userId(), claims.tenantId(), claims.role(), claims.email()));
                        MDC.put(RequestIdFilter.MDC_TENANT_ID, claims.tenantId().toString());
                        MDC.put(RequestIdFilter.MDC_USER_ID, claims.userId().toString());
                        var authentication = new UsernamePasswordAuthenticationToken(
                                claims.userId().toString(),
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + claims.role())));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    } else {
                        SecurityContextHolder.clearContext();
                    }
                } catch (IllegalArgumentException ex) {
                    SecurityContextHolder.clearContext();
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            MDC.remove(RequestIdFilter.MDC_TENANT_ID);
            MDC.remove(RequestIdFilter.MDC_USER_ID);
        }
    }

    private boolean isActivePrincipal(JwtService.AccessClaims claims) {
        UserAccount user = users.findById(claims.userId()).orElse(null);
        if (user == null
                || user.getStatus() != AccountStatus.ACTIVE
                || !user.getTenantId().equals(claims.tenantId())) {
            return false;
        }
        Tenant tenant = tenants.findById(claims.tenantId()).orElse(null);
        return tenant != null && tenant.getStatus() == AccountStatus.ACTIVE;
    }
}
