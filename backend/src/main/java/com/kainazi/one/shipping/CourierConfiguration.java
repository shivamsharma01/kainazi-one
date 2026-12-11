package com.kainazi.one.shipping;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "courier_configurations")
public class CourierConfiguration {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_code", nullable = false, length = 32)
    private CourierProviderCode providerCode;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CourierConfigStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CourierEnvironment environment;

    @Column(name = "capabilities_json", nullable = false, length = 500)
    private String capabilitiesJson;

    @Column(name = "credentials_ciphertext", columnDefinition = "TEXT")
    private String credentialsCiphertext;

    @Column(name = "credentials_configured", nullable = false)
    private boolean credentialsConfigured;

    @Column(name = "created_by_user_id", nullable = false, length = 36)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CourierConfiguration() {
    }

    public CourierConfiguration(
            UUID id,
            UUID tenantId,
            CourierProviderCode providerCode,
            String displayName,
            CourierConfigStatus status,
            CourierEnvironment environment,
            String capabilitiesJson,
            String credentialsCiphertext,
            boolean credentialsConfigured,
            UUID createdByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.providerCode = providerCode;
        this.displayName = displayName;
        this.status = status;
        this.environment = environment;
        this.capabilitiesJson = capabilitiesJson;
        this.credentialsCiphertext = credentialsCiphertext;
        this.credentialsConfigured = credentialsConfigured;
        this.createdByUserId = createdByUserId;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public CourierProviderCode getProviderCode() { return providerCode; }
    public String getDisplayName() { return displayName; }
    public CourierConfigStatus getStatus() { return status; }
    public CourierEnvironment getEnvironment() { return environment; }
    public String getCapabilitiesJson() { return capabilitiesJson; }
    public String getCredentialsCiphertext() { return credentialsCiphertext; }
    public boolean isCredentialsConfigured() { return credentialsConfigured; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void update(
            String displayName,
            CourierConfigStatus status,
            CourierEnvironment environment,
            String capabilitiesJson,
            String credentialsCiphertext,
            boolean credentialsConfigured,
            Instant updatedAt) {
        this.displayName = displayName;
        this.status = status;
        this.environment = environment;
        this.capabilitiesJson = capabilitiesJson;
        if (credentialsCiphertext != null) {
            this.credentialsCiphertext = credentialsCiphertext;
            this.credentialsConfigured = credentialsConfigured;
        }
        this.updatedAt = updatedAt;
    }

    public void deactivate(Instant updatedAt) {
        this.status = CourierConfigStatus.INACTIVE;
        this.updatedAt = updatedAt;
    }
}
