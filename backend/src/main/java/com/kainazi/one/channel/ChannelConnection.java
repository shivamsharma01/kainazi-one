package com.kainazi.one.channel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

/**
 * DynamicUpdate: marketplace adapters may rotate encrypted credentials (e.g. Myntra access tokens) in a
 * separate transaction while a caller still holds a stale copy of this entity; only changed columns may be written.
 */
@Entity
@DynamicUpdate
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

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_type", nullable = false, length = 32)
    private ChannelAuthType authType;

    @Enumerated(EnumType.STRING)
    @Column(name = "auth_status", nullable = false, length = 32)
    private ChannelAuthStatus authStatus;

    @Column(name = "credentials_ciphertext", columnDefinition = "TEXT")
    private String credentialsCiphertext;

    @Column(name = "credentials_configured", nullable = false)
    private boolean credentialsConfigured;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(name = "last_auth_at")
    private Instant lastAuthAt;

    @Column(name = "last_sync_at")
    private Instant lastSyncAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_health", nullable = false, length = 32)
    private ChannelSyncHealth syncHealth;

    @Column(name = "integration_version", length = 40)
    private String integrationVersion;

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
        this.authType = ChannelAuthType.NONE;
        this.authStatus = ChannelAuthStatus.NOT_CONFIGURED;
        this.credentialsConfigured = false;
        this.syncHealth = ChannelSyncHealth.UNKNOWN;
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

    public ChannelAuthType getAuthType() {
        return authType;
    }

    public ChannelAuthStatus getAuthStatus() {
        return authStatus;
    }

    public String getCredentialsCiphertext() {
        return credentialsCiphertext;
    }

    public boolean isCredentialsConfigured() {
        return credentialsConfigured;
    }

    public Instant getTokenExpiresAt() {
        return tokenExpiresAt;
    }

    public Instant getLastAuthAt() {
        return lastAuthAt;
    }

    public Instant getLastSyncAt() {
        return lastSyncAt;
    }

    public ChannelSyncHealth getSyncHealth() {
        return syncHealth;
    }

    public String getIntegrationVersion() {
        return integrationVersion;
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

    public void applyCredentials(
            ChannelAuthType authType,
            String credentialsCiphertext,
            Instant tokenExpiresAt,
            String integrationVersion,
            Instant at) {
        this.authType = authType;
        this.credentialsCiphertext = credentialsCiphertext;
        this.credentialsConfigured = credentialsCiphertext != null && !credentialsCiphertext.isBlank();
        this.authStatus = this.credentialsConfigured ? ChannelAuthStatus.CONFIGURED : ChannelAuthStatus.NOT_CONFIGURED;
        this.tokenExpiresAt = tokenExpiresAt;
        this.integrationVersion = integrationVersion;
        this.lastAuthAt = at;
        this.updatedAt = at;
    }

    /** Replaces only the encrypted credential blob (token rotation) without touching auth status. */
    public void rotateCredentials(String credentialsCiphertext, Instant tokenExpiresAt, Instant at) {
        this.credentialsCiphertext = credentialsCiphertext;
        this.credentialsConfigured = credentialsCiphertext != null && !credentialsCiphertext.isBlank();
        this.tokenExpiresAt = tokenExpiresAt;
        this.updatedAt = at;
    }

    public void markAuthHealth(ChannelAuthStatus authStatus, Instant at) {
        this.authStatus = authStatus;
        this.lastAuthAt = at;
        this.updatedAt = at;
    }

    public void markAuthSuccess(Instant tokenExpiresAt, String integrationVersion, Instant at) {
        this.authStatus = ChannelAuthStatus.HEALTHY;
        if (tokenExpiresAt != null) {
            this.tokenExpiresAt = tokenExpiresAt;
        }
        if (integrationVersion != null && !integrationVersion.isBlank()) {
            this.integrationVersion = integrationVersion;
        }
        this.lastAuthAt = at;
        this.updatedAt = at;
    }

    public void markSync(ChannelSyncHealth syncHealth, Instant at) {
        this.syncHealth = syncHealth;
        this.lastSyncAt = at;
        this.updatedAt = at;
    }
}
