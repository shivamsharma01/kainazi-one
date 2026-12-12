package com.kainazi.one.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class SalesOrder {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "external_order_id", length = 120)
    private String externalOrderId;

    @Column(name = "internal_order_number", nullable = false, length = 40)
    private String internalOrderNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_source", nullable = false, length = 32)
    private OrderSource orderSource;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private OrderStatus status;

    @Column(name = "order_date", nullable = false)
    private Instant orderDate;

    @Column(name = "customer_name", nullable = false, length = 160)
    private String customerName;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(name = "customer_phone", length = 40)
    private String customerPhone;

    @Column(name = "shipping_line1", nullable = false, length = 200)
    private String shippingLine1;

    @Column(name = "shipping_line2", length = 200)
    private String shippingLine2;

    @Column(name = "shipping_city", nullable = false, length = 100)
    private String shippingCity;

    @Column(name = "shipping_state", nullable = false, length = 100)
    private String shippingState;

    @Column(name = "shipping_postal_code", nullable = false, length = 20)
    private String shippingPostalCode;

    @Column(name = "shipping_country", nullable = false, length = 100)
    private String shippingCountry;

    @Column(name = "billing_line1", length = 200)
    private String billingLine1;

    @Column(name = "billing_line2", length = 200)
    private String billingLine2;

    @Column(name = "billing_city", length = 100)
    private String billingCity;

    @Column(name = "billing_state", length = 100)
    private String billingState;

    @Column(name = "billing_postal_code", length = 20)
    private String billingPostalCode;

    @Column(name = "billing_country", length = 100)
    private String billingCountry;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "shipping_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal shippingAmount;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Column(length = 1000)
    private String notes;

    @Column(name = "sla_deadline")
    private Instant slaDeadline;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected SalesOrder() {
    }

    public SalesOrder(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String externalOrderId,
            String internalOrderNumber,
            OrderSource orderSource,
            OrderStatus status,
            Instant orderDate,
            String customerName,
            String customerEmail,
            String customerPhone,
            String shippingLine1,
            String shippingLine2,
            String shippingCity,
            String shippingState,
            String shippingPostalCode,
            String shippingCountry,
            String billingLine1,
            String billingLine2,
            String billingCity,
            String billingState,
            String billingPostalCode,
            String billingCountry,
            String currency,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            String notes,
            Instant createdAt,
            Instant updatedAt) {
        this(
                id,
                tenantId,
                channelConnectionId,
                externalOrderId,
                internalOrderNumber,
                orderSource,
                status,
                orderDate,
                customerName,
                customerEmail,
                customerPhone,
                shippingLine1,
                shippingLine2,
                shippingCity,
                shippingState,
                shippingPostalCode,
                shippingCountry,
                billingLine1,
                billingLine2,
                billingCity,
                billingState,
                billingPostalCode,
                billingCountry,
                currency,
                subtotal,
                discountAmount,
                taxAmount,
                shippingAmount,
                totalAmount,
                notes,
                null,
                createdAt,
                updatedAt);
    }

    public SalesOrder(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String externalOrderId,
            String internalOrderNumber,
            OrderSource orderSource,
            OrderStatus status,
            Instant orderDate,
            String customerName,
            String customerEmail,
            String customerPhone,
            String shippingLine1,
            String shippingLine2,
            String shippingCity,
            String shippingState,
            String shippingPostalCode,
            String shippingCountry,
            String billingLine1,
            String billingLine2,
            String billingCity,
            String billingState,
            String billingPostalCode,
            String billingCountry,
            String currency,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal shippingAmount,
            BigDecimal totalAmount,
            String notes,
            Instant slaDeadline,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.externalOrderId = externalOrderId;
        this.internalOrderNumber = internalOrderNumber;
        this.orderSource = orderSource;
        this.status = status;
        this.orderDate = orderDate;
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.customerPhone = customerPhone;
        this.shippingLine1 = shippingLine1;
        this.shippingLine2 = shippingLine2;
        this.shippingCity = shippingCity;
        this.shippingState = shippingState;
        this.shippingPostalCode = shippingPostalCode;
        this.shippingCountry = shippingCountry;
        this.billingLine1 = billingLine1;
        this.billingLine2 = billingLine2;
        this.billingCity = billingCity;
        this.billingState = billingState;
        this.billingPostalCode = billingPostalCode;
        this.billingCountry = billingCountry;
        this.currency = currency;
        this.subtotal = subtotal;
        this.discountAmount = discountAmount;
        this.taxAmount = taxAmount;
        this.shippingAmount = shippingAmount;
        this.totalAmount = totalAmount;
        this.notes = notes;
        this.slaDeadline = slaDeadline;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getChannelConnectionId() {
        return channelConnectionId;
    }

    public String getExternalOrderId() {
        return externalOrderId;
    }

    public String getInternalOrderNumber() {
        return internalOrderNumber;
    }

    public OrderSource getOrderSource() {
        return orderSource;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getOrderDate() {
        return orderDate;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public String getShippingLine1() {
        return shippingLine1;
    }

    public String getShippingLine2() {
        return shippingLine2;
    }

    public String getShippingCity() {
        return shippingCity;
    }

    public String getShippingState() {
        return shippingState;
    }

    public String getShippingPostalCode() {
        return shippingPostalCode;
    }

    public String getShippingCountry() {
        return shippingCountry;
    }

    public String getBillingLine1() {
        return billingLine1;
    }

    public String getBillingLine2() {
        return billingLine2;
    }

    public String getBillingCity() {
        return billingCity;
    }

    public String getBillingState() {
        return billingState;
    }

    public String getBillingPostalCode() {
        return billingPostalCode;
    }

    public String getBillingCountry() {
        return billingCountry;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getShippingAmount() {
        return shippingAmount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getSlaDeadline() {
        return slaDeadline;
    }

    public void assignSlaDeadline(Instant slaDeadline, Instant updatedAt) {
        this.slaDeadline = slaDeadline;
        this.updatedAt = updatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public void transitionTo(OrderStatus next, Instant updatedAt) {
        OrderStatusTransitions.requireAllowed(this.status, next);
        this.status = next;
        this.updatedAt = updatedAt;
    }
}
