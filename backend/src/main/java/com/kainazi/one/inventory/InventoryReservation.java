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
@Table(name = "inventory_reservations")
public class InventoryReservation {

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

    @Column(name = "reference_id", nullable = false, length = 120)
    private String referenceId;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReservationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InventoryReservation() {
    }

    public InventoryReservation(
            UUID id,
            UUID tenantId,
            UUID skuId,
            UUID warehouseId,
            UUID balanceId,
            String referenceId,
            int quantity,
            ReservationStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.skuId = skuId;
        this.warehouseId = warehouseId;
        this.balanceId = balanceId;
        this.referenceId = referenceId;
        this.quantity = quantity;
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

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getBalanceId() {
        return balanceId;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public int getQuantity() {
        return quantity;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void release(Instant updatedAt) {
        if (status != ReservationStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active reservations can be released");
        }
        this.status = ReservationStatus.RELEASED;
        this.updatedAt = updatedAt;
    }

    /** Releases part of an active reservation; marks RELEASED when remaining quantity hits zero. */
    public void releaseQuantity(int quantityToRelease, Instant updatedAt) {
        if (status != ReservationStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active reservations can be released");
        }
        if (quantityToRelease < 1 || quantityToRelease > quantity) {
            throw new IllegalArgumentException("Release quantity exceeds outstanding reservation");
        }
        this.quantity = quantity - quantityToRelease;
        if (this.quantity == 0) {
            this.status = ReservationStatus.RELEASED;
        }
        this.updatedAt = updatedAt;
    }

    public void increaseQuantity(int quantityToAdd, Instant updatedAt) {
        if (status != ReservationStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active reservations can be increased");
        }
        if (quantityToAdd < 1) {
            throw new IllegalArgumentException("Increase quantity must be at least 1");
        }
        this.quantity = quantity + quantityToAdd;
        this.updatedAt = updatedAt;
    }

    public void consume(int quantityToConsume, Instant updatedAt) {
        if (status != ReservationStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active reservations can be consumed");
        }
        if (quantityToConsume < 1 || quantityToConsume > quantity) {
            throw new IllegalArgumentException("Consume quantity exceeds outstanding reservation");
        }
        this.quantity = quantity - quantityToConsume;
        if (this.quantity == 0) {
            this.status = ReservationStatus.CONSUMED;
        }
        this.updatedAt = updatedAt;
    }
}
