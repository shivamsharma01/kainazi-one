package com.kainazi.one.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_balances")
public class InventoryBalance {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "on_hand_quantity", nullable = false)
    private int onHandQuantity;

    @Column(name = "reserved_quantity", nullable = false)
    private int reservedQuantity;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InventoryBalance() {
    }

    public InventoryBalance(
            UUID id,
            UUID tenantId,
            UUID skuId,
            UUID warehouseId,
            int onHandQuantity,
            int reservedQuantity,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.skuId = skuId;
        this.warehouseId = warehouseId;
        this.onHandQuantity = onHandQuantity;
        this.reservedQuantity = reservedQuantity;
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

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public int getOnHandQuantity() {
        return onHandQuantity;
    }

    public int getReservedQuantity() {
        return reservedQuantity;
    }

    public int getAvailableQuantity() {
        return onHandQuantity - reservedQuantity;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void applyOnHandDelta(int delta, Instant updatedAt) {
        long next = (long) onHandQuantity + (long) delta;
        if (next < 0) {
            throw new IllegalArgumentException("On-hand quantity cannot be negative");
        }
        if (next > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("On-hand quantity would overflow the supported integer range");
        }
        if (next < reservedQuantity) {
            throw new IllegalArgumentException("On-hand quantity cannot fall below reserved quantity");
        }
        this.onHandQuantity = (int) next;
        this.updatedAt = updatedAt;
    }

    public void applyReservedDelta(int delta, Instant updatedAt) {
        int next = reservedQuantity + delta;
        if (next < 0) {
            throw new IllegalArgumentException("Reserved quantity cannot be negative");
        }
        if (next > onHandQuantity) {
            throw new IllegalArgumentException("Reserved quantity cannot exceed on-hand quantity");
        }
        this.reservedQuantity = next;
        this.updatedAt = updatedAt;
    }

    public void applyOrderDeduction(int quantity, Instant updatedAt) {
        if (quantity < 1) {
            throw new IllegalArgumentException("Deduction quantity must be at least 1");
        }
        if (quantity > reservedQuantity) {
            throw new IllegalArgumentException("Cannot deduct more than the reserved quantity");
        }
        if (quantity > onHandQuantity) {
            throw new IllegalArgumentException("Cannot deduct more than the on-hand quantity");
        }
        this.onHandQuantity -= quantity;
        this.reservedQuantity -= quantity;
        this.updatedAt = updatedAt;
    }
}
