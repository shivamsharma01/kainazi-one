package com.kainazi.one.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "channel_sku_mappings")
public class ChannelSkuMapping {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "external_product_id", length = 120)
    private String externalProductId;

    @Column(name = "external_sku_id", nullable = false, length = 120)
    private String externalSkuId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private MappingStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChannelSkuMapping() {
    }

    public ChannelSkuMapping(
            UUID id,
            UUID tenantId,
            UUID skuId,
            UUID channelConnectionId,
            String externalProductId,
            String externalSkuId,
            MappingStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.skuId = skuId;
        this.channelConnectionId = channelConnectionId;
        this.externalProductId = externalProductId;
        this.externalSkuId = externalSkuId;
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

    public UUID getSkuId() {
        return skuId;
    }

    public UUID getChannelConnectionId() {
        return channelConnectionId;
    }

    public String getExternalProductId() {
        return externalProductId;
    }

    public String getExternalSkuId() {
        return externalSkuId;
    }

    public MappingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(String externalProductId, String externalSkuId, MappingStatus status, Instant updatedAt) {
        this.externalProductId = externalProductId;
        this.externalSkuId = externalSkuId;
        this.status = status;
        this.updatedAt = updatedAt;
    }
}
