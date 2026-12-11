package com.kainazi.one.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String companyName,
            @NotBlank @Size(max = 120) String displayName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {
    }

    public record CreateMemberRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(max = 120) String displayName,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, CurrentUserResponse user) {
    }

    public record CurrentUserResponse(
            UUID userId,
            String email,
            String displayName,
            String role,
            UUID tenantId,
            String tenantName,
            String tenantSlug) {
    }

    public record MemberResponse(UUID userId, String email, String displayName, String role, UUID tenantId) {
    }
}
