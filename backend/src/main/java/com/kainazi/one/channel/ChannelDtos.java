package com.kainazi.one.channel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChannelDtos {

    private ChannelDtos() {
    }

    public record CreateChannelRequest(
            @NotNull ChannelType channelType,
            @NotBlank @Size(max = 120) String displayName,
            @Size(max = 120) String externalAccountId) {
    }

    public record UpdateChannelRequest(
            @NotBlank @Size(max = 120) String displayName,
            @Size(max = 120) String externalAccountId) {
    }

    public record UpdateChannelStatusRequest(@NotNull ChannelConnectionStatus status) {
    }

    public record ChannelResponse(
            UUID id,
            UUID tenantId,
            ChannelType channelType,
            String displayName,
            String externalAccountId,
            ChannelConnectionStatus status,
            ChannelAuthType authType,
            ChannelAuthStatus authStatus,
            boolean credentialsConfigured,
            Instant tokenExpiresAt,
            Instant lastAuthAt,
            Instant lastSyncAt,
            ChannelSyncHealth syncHealth,
            String integrationVersion,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ChannelPageResponse(
            List<ChannelResponse> items,
            int page,
            int size,
            long totalItems,
            int totalPages) {
    }
}
