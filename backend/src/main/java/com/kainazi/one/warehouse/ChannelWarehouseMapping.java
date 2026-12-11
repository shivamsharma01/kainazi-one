package com.kainazi.one.warehouse;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "channel_warehouse_mappings")
public class ChannelWarehouseMapping {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "external_warehouse_id", nullable = false, length = 120)
    private String externalWarehouseId;

    @Column(name = "external_warehouse_name", length = 160)
    private String externalWarehouseName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private WarehouseMappingStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ChannelWarehouseMapping() {
    }

    public ChannelWarehouseMapping(
            UUID id,
            UUID tenantId,
            UUID warehouseId,
            UUID channelConnectionId,
            String externalWarehouseId,
            String externalWarehouseName,
            WarehouseMappingStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.warehouseId = warehouseId;
        this.channelConnectionId = channelConnectionId;
        this.externalWarehouseId = externalWarehouseId;
        this.externalWarehouseName = externalWarehouseName;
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

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getChannelConnectionId() {
        return channelConnectionId;
    }

    public String getExternalWarehouseId() {
        return externalWarehouseId;
    }

    public String getExternalWarehouseName() {
        return externalWarehouseName;
    }

    public WarehouseMappingStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(
            String externalWarehouseId,
            String externalWarehouseName,
            WarehouseMappingStatus status,
            Instant updatedAt) {
        this.externalWarehouseId = externalWarehouseId;
        this.externalWarehouseName = externalWarehouseName;
        this.status = status;
        this.updatedAt = updatedAt;
    }
}
