package com.kainazi.one.fulfillment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "packages")
public class FulfillmentPackage {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "fulfillment_id", nullable = false, length = 36)
    private UUID fulfillmentId;

    @Column(name = "package_reference", nullable = false, length = 40)
    private String packageReference;

    @Column(name = "weight_kg", precision = 10, scale = 3)
    private BigDecimal weightKg;

    @Column(name = "length_cm", precision = 10, scale = 2)
    private BigDecimal lengthCm;

    @Column(name = "width_cm", precision = 10, scale = 2)
    private BigDecimal widthCm;

    @Column(name = "height_cm", precision = 10, scale = 2)
    private BigDecimal heightCm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private PackageStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FulfillmentPackage() {
    }

    public FulfillmentPackage(
            UUID id,
            UUID tenantId,
            UUID fulfillmentId,
            String packageReference,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.fulfillmentId = fulfillmentId;
        this.packageReference = packageReference;
        this.status = PackageStatus.OPEN;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getFulfillmentId() {
        return fulfillmentId;
    }

    public String getPackageReference() {
        return packageReference;
    }

    public BigDecimal getWeightKg() {
        return weightKg;
    }

    public BigDecimal getLengthCm() {
        return lengthCm;
    }

    public BigDecimal getWidthCm() {
        return widthCm;
    }

    public BigDecimal getHeightCm() {
        return heightCm;
    }

    public PackageStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateDimensions(
            BigDecimal weightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm, Instant updatedAt) {
        requireMutable();
        this.weightKg = weightKg;
        this.lengthCm = lengthCm;
        this.widthCm = widthCm;
        this.heightCm = heightCm;
        this.updatedAt = updatedAt;
    }

    public void markPacked(Instant updatedAt) {
        requireMutable();
        this.status = PackageStatus.PACKED;
        this.updatedAt = updatedAt;
    }

    public void markDispatched(Instant updatedAt) {
        if (status != PackageStatus.PACKED) {
            throw new IllegalArgumentException("Only packed packages can be dispatched");
        }
        this.status = PackageStatus.DISPATCHED;
        this.updatedAt = updatedAt;
    }

    public void requireMutable() {
        if (status == PackageStatus.DISPATCHED) {
            throw new IllegalArgumentException("Dispatched packages cannot be modified");
        }
    }
}
