package com.kainazi.one.identity;

import com.kainazi.one.security.JwtProperties;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final IdentityService identityService;
    private final JwtProperties jwtProperties;
    private final AuthProperties authProperties;

    public AuthController(
            IdentityService identityService, JwtProperties jwtProperties, AuthProperties authProperties) {
        this.identityService = identityService;
        this.jwtProperties = jwtProperties;
        this.authProperties = authProperties;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.TokenResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
        IdentityService.IssuedSession session = identityService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, issueCookie(session.refreshToken()))
                .body(session.body());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDtos.TokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        IdentityService.IssuedSession session = identityService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, issueCookie(session.refreshToken()))
                .body(session.body());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.TokenResponse> refresh(
            @CookieValue(name = RefreshCookies.NAME, required = false) String refreshToken) {
        IdentityService.IssuedSession session = identityService.refresh(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, issueCookie(session.refreshToken()))
                .body(session.body());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshCookies.NAME, required = false) String refreshToken) {
        identityService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(
                        HttpHeaders.SET_COOKIE,
                        RefreshCookies.clear(authProperties.refreshCookieSecure()).toString())
                .build();
    }

    private String issueCookie(String refreshToken) {
        return RefreshCookies.issue(
                        refreshToken, jwtProperties.refreshTokenTtl(), authProperties.refreshCookieSecure())
                .toString();
    }
}
