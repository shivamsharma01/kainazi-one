package com.kainazi.one.inventory;

public enum InventoryMovementType {
    OPENING_STOCK,
    STOCK_IN,
    STOCK_OUT,
    ADJUSTMENT_IN,
    ADJUSTMENT_OUT,
    RESERVATION,
    RESERVATION_RELEASE,
    ORDER_DEDUCTION,
    CUSTOMER_RETURN,
    RTO_RESTOCK,
    WRITE_OFF
}
