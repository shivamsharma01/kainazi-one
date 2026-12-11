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
@Table(name = "skus")
public class Sku {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "product_id", nullable = false, length = 36)
    private UUID productId;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "seller_sku_code", nullable = false, length = 80)
    private String sellerSkuCode;

    @Column(length = 80)
    private String barcode;

    @Column(name = "variant_attributes", length = 255)
    private String variantAttributes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CatalogStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Sku() {
    }

    public Sku(
            UUID id,
            UUID productId,
            UUID tenantId,
            String sellerSkuCode,
            String barcode,
            String variantAttributes,
            CatalogStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.productId = productId;
        this.tenantId = tenantId;
        this.sellerSkuCode = sellerSkuCode;
        this.barcode = barcode;
        this.variantAttributes = variantAttributes;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getProductId() {
        return productId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getSellerSkuCode() {
        return sellerSkuCode;
    }

    public String getBarcode() {
        return barcode;
    }

    public String getVariantAttributes() {
        return variantAttributes;
    }

    public CatalogStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(String sellerSkuCode, String barcode, String variantAttributes, Instant updatedAt) {
        this.sellerSkuCode = sellerSkuCode;
        this.barcode = barcode;
        this.variantAttributes = variantAttributes;
        this.updatedAt = updatedAt;
    }

    public void archive(Instant updatedAt) {
        this.status = CatalogStatus.ARCHIVED;
        this.updatedAt = updatedAt;
    }
}
