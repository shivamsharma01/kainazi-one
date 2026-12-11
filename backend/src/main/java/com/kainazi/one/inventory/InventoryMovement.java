package com.kainazi.one.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_movements")
public class InventoryMovement {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "balance_id", nullable = false, length = 36)
    private UUID balanceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 32)
    private InventoryMovementType movementType;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "on_hand_before", nullable = false)
    private int onHandBefore;

    @Column(name = "on_hand_after", nullable = false)
    private int onHandAfter;

    @Column(name = "reserved_before", nullable = false)
    private int reservedBefore;

    @Column(name = "reserved_after", nullable = false)
    private int reservedAfter;

    @Column(length = 500)
    private String reason;

    @Column(name = "reference_id", length = 120)
    private String referenceId;

    @Column(name = "performed_by_user_id", nullable = false, length = 36)
    private UUID performedByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected InventoryMovement() {
    }

    public InventoryMovement(
            UUID id,
            UUID tenantId,
            UUID skuId,
            UUID warehouseId,
            UUID balanceId,
            InventoryMovementType movementType,
            int quantity,
            int onHandBefore,
            int onHandAfter,
            int reservedBefore,
            int reservedAfter,
            String reason,
            String referenceId,
            UUID performedByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.skuId = skuId;
        this.warehouseId = warehouseId;
        this.balanceId = balanceId;
        this.movementType = movementType;
        this.quantity = quantity;
        this.onHandBefore = onHandBefore;
        this.onHandAfter = onHandAfter;
        this.reservedBefore = reservedBefore;
        this.reservedAfter = reservedAfter;
        this.reason = reason;
        this.referenceId = referenceId;
        this.performedByUserId = performedByUserId;
        this.createdAt = createdAt;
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

    public UUID getBalanceId() {
        return balanceId;
    }

    public InventoryMovementType getMovementType() {
        return movementType;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getOnHandBefore() {
        return onHandBefore;
    }

    public int getOnHandAfter() {
        return onHandAfter;
    }

    public int getReservedBefore() {
        return reservedBefore;
    }

    public int getReservedAfter() {
        return reservedAfter;
    }

    public String getReason() {
        return reason;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public UUID getPerformedByUserId() {
        return performedByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
