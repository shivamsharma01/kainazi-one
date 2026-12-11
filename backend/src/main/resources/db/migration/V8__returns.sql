ALTER TABLE inventory_movements DROP CHECK chk_inventory_movements_type;
ALTER TABLE inventory_movements
    ADD CONSTRAINT chk_inventory_movements_type CHECK (movement_type IN (
        'OPENING_STOCK',
        'STOCK_IN',
        'STOCK_OUT',
        'ADJUSTMENT_IN',
        'ADJUSTMENT_OUT',
        'RESERVATION',
        'RESERVATION_RELEASE',
        'ORDER_DEDUCTION',
        'CUSTOMER_RETURN',
        'RTO_RESTOCK'
    ));

ALTER TABLE inventory_reservations DROP CHECK chk_inventory_reservations_quantity;
ALTER TABLE inventory_reservations
    ADD CONSTRAINT chk_inventory_reservations_quantity CHECK (quantity >= 0);

CREATE TABLE returns (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    return_number VARCHAR(40) NOT NULL,
    order_id CHAR(36) NOT NULL,
    fulfillment_id CHAR(36) NULL,
    shipment_id CHAR(36) NULL,
    return_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    notes VARCHAR(1000) NULL,
    created_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    received_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_returns_tenant_number (tenant_id, return_number),
    KEY idx_returns_tenant_status (tenant_id, status),
    KEY idx_returns_tenant_type (tenant_id, return_type),
    KEY idx_returns_order (tenant_id, order_id),
    KEY idx_returns_shipment (tenant_id, shipment_id),
    KEY idx_returns_warehouse_created (tenant_id, created_at),
    CONSTRAINT fk_returns_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_returns_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_returns_fulfillment FOREIGN KEY (fulfillment_id) REFERENCES fulfillments (id),
    CONSTRAINT fk_returns_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT fk_returns_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_returns_type CHECK (return_type IN ('CUSTOMER_RETURN', 'RTO')),
    CONSTRAINT chk_returns_status CHECK (status IN (
        'REQUESTED',
        'APPROVED',
        'IN_TRANSIT',
        'RECEIVED',
        'INSPECTING',
        'COMPLETED',
        'REJECTED',
        'CANCELLED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE return_items (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    return_id CHAR(36) NOT NULL,
    order_item_id CHAR(36) NOT NULL,
    sku_id CHAR(36) NOT NULL,
    warehouse_id CHAR(36) NOT NULL,
    receiving_warehouse_id CHAR(36) NULL,
    requested_quantity INT NOT NULL,
    received_quantity INT NOT NULL,
    accepted_quantity INT NOT NULL,
    rejected_quantity INT NOT NULL,
    restocked_quantity INT NOT NULL,
    reason VARCHAR(500) NULL,
    inspection_notes VARCHAR(1000) NULL,
    disposition VARCHAR(32) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_return_items_return (return_id),
    KEY idx_return_items_order_item (tenant_id, order_item_id),
    KEY idx_return_items_warehouse (tenant_id, warehouse_id),
    KEY idx_return_items_receiving_warehouse (tenant_id, receiving_warehouse_id),
    CONSTRAINT fk_return_items_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_return_items_return FOREIGN KEY (return_id) REFERENCES returns (id),
    CONSTRAINT fk_return_items_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT fk_return_items_sku FOREIGN KEY (sku_id) REFERENCES skus (id),
    CONSTRAINT fk_return_items_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_return_items_receiving_warehouse FOREIGN KEY (receiving_warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT chk_return_items_requested CHECK (requested_quantity > 0),
    CONSTRAINT chk_return_items_received CHECK (received_quantity >= 0),
    CONSTRAINT chk_return_items_accepted CHECK (accepted_quantity >= 0),
    CONSTRAINT chk_return_items_rejected CHECK (rejected_quantity >= 0),
    CONSTRAINT chk_return_items_restocked CHECK (restocked_quantity >= 0),
    CONSTRAINT chk_return_items_disposition CHECK (
        disposition IS NULL OR disposition IN (
            'RESTOCK', 'DAMAGED', 'DEFECTIVE', 'MISSING_PARTS', 'DISPOSE', 'QUARANTINE'
        )
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE return_status_history (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    return_id CHAR(36) NOT NULL,
    previous_status VARCHAR(32) NULL,
    new_status VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NULL,
    performed_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_return_status_history_return (return_id, created_at),
    CONSTRAINT fk_return_status_history_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_return_status_history_return FOREIGN KEY (return_id) REFERENCES returns (id),
    CONSTRAINT fk_return_status_history_user FOREIGN KEY (performed_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_return_status_history_new CHECK (new_status IN (
        'REQUESTED',
        'APPROVED',
        'IN_TRANSIT',
        'RECEIVED',
        'INSPECTING',
        'COMPLETED',
        'REJECTED',
        'CANCELLED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE return_item_history (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    return_id CHAR(36) NOT NULL,
    return_item_id CHAR(36) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    disposition VARCHAR(32) NULL,
    received_quantity INT NULL,
    accepted_quantity INT NULL,
    rejected_quantity INT NULL,
    restocked_quantity INT NULL,
    notes VARCHAR(1000) NULL,
    performed_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_return_item_history_item (return_item_id, created_at),
    KEY idx_return_item_history_return (return_id, created_at),
    CONSTRAINT fk_return_item_history_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_return_item_history_return FOREIGN KEY (return_id) REFERENCES returns (id),
    CONSTRAINT fk_return_item_history_item FOREIGN KEY (return_item_id) REFERENCES return_items (id),
    CONSTRAINT fk_return_item_history_user FOREIGN KEY (performed_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_return_item_history_event CHECK (event_type IN ('RECEIVE', 'INSPECT', 'RESTOCK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
