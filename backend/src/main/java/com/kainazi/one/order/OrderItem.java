package com.kainazi.one.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "order_id", nullable = false, length = 36)
    private UUID orderId;

    @Column(name = "sku_id", nullable = false, length = 36)
    private UUID skuId;

    @Column(name = "warehouse_id", nullable = false, length = 36)
    private UUID warehouseId;

    @Column(name = "seller_sku_code", nullable = false, length = 120)
    private String sellerSkuCode;

    @Column(name = "product_name", nullable = false, length = 200)
    private String productName;

    @Column(name = "external_line_id", length = 120)
    private String externalLineId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal discount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal tax;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 2)
    private BigDecimal lineTotal;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected OrderItem() {
    }

    public OrderItem(
            UUID id,
            UUID tenantId,
            UUID orderId,
            UUID skuId,
            UUID warehouseId,
            String sellerSkuCode,
            String productName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal discount,
            BigDecimal tax,
            BigDecimal lineTotal,
            Instant createdAt) {
        this(
                id,
                tenantId,
                orderId,
                skuId,
                warehouseId,
                sellerSkuCode,
                productName,
                null,
                quantity,
                unitPrice,
                discount,
                tax,
                lineTotal,
                createdAt);
    }

    public OrderItem(
            UUID id,
            UUID tenantId,
            UUID orderId,
            UUID skuId,
            UUID warehouseId,
            String sellerSkuCode,
            String productName,
            String externalLineId,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal discount,
            BigDecimal tax,
            BigDecimal lineTotal,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.orderId = orderId;
        this.skuId = skuId;
        this.warehouseId = warehouseId;
        this.sellerSkuCode = sellerSkuCode;
        this.productName = productName;
        this.externalLineId = externalLineId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.discount = discount;
        this.tax = tax;
        this.lineTotal = lineTotal;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getSkuId() {
        return skuId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public String getSellerSkuCode() {
        return sellerSkuCode;
    }

    public String getProductName() {
        return productName;
    }

    public String getExternalLineId() {
        return externalLineId;
    }

    public void assignWarehouse(UUID warehouseId) {
        this.warehouseId = warehouseId;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public BigDecimal getTax() {
        return tax;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
