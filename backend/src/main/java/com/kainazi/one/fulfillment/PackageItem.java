package com.kainazi.one.fulfillment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "package_items")
public class PackageItem {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "package_id", nullable = false, length = 36)
    private UUID packageId;

    @Column(name = "fulfillment_item_id", nullable = false, length = 36)
    private UUID fulfillmentItemId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PackageItem() {
    }

    public PackageItem(
            UUID id, UUID tenantId, UUID packageId, UUID fulfillmentItemId, int quantity, Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.packageId = packageId;
        this.fulfillmentItemId = fulfillmentItemId;
        this.quantity = quantity;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getPackageId() {
        return packageId;
    }

    public UUID getFulfillmentItemId() {
        return fulfillmentItemId;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
