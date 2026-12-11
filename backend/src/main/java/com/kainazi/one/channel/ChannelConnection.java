package com.kainazi.one.channel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "channel_connections")
public class ChannelConnection {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel_type", nullable = false, length = 32)
    private ChannelType channelType;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "external_account_id", length = 120)
    private String externalAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ChannelConnectionStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChannelConnection() {
    }

    public ChannelConnection(
            UUID id,
            UUID tenantId,
            ChannelType channelType,
            String displayName,
            String externalAccountId,
            ChannelConnectionStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelType = channelType;
        this.displayName = displayName;
        this.externalAccountId = externalAccountId;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public ChannelType getChannelType() {
        return channelType;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getExternalAccountId() {
        return externalAccountId;
    }

    public ChannelConnectionStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateMetadata(String displayName, String externalAccountId, Instant updatedAt) {
        this.displayName = displayName;
        this.externalAccountId = externalAccountId;
        this.updatedAt = updatedAt;
    }

    public void changeStatus(ChannelConnectionStatus status, Instant updatedAt) {
        this.status = status;
        this.updatedAt = updatedAt;
    }
}
