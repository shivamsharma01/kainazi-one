ALTER TABLE orders DROP CHECK chk_orders_status;
ALTER TABLE orders
    ADD CONSTRAINT chk_orders_status CHECK (status IN (
        'NEW',
        'ON_HOLD',
        'CONFIRMED',
        'PROCESSING',
        'PARTIALLY_FULFILLED',
        'FULFILLED',
        'CANCELLED'
    ));

ALTER TABLE order_status_history DROP CHECK chk_order_status_history_new;
ALTER TABLE order_status_history
    ADD CONSTRAINT chk_order_status_history_new CHECK (new_status IN (
        'NEW',
        'ON_HOLD',
        'CONFIRMED',
        'PROCESSING',
        'PARTIALLY_FULFILLED',
        'FULFILLED',
        'CANCELLED'
    ));

ALTER TABLE inventory_reservations DROP CHECK chk_inventory_reservations_status;
ALTER TABLE inventory_reservations
    ADD CONSTRAINT chk_inventory_reservations_status CHECK (status IN ('ACTIVE', 'RELEASED', 'CONSUMED'));

CREATE TABLE fulfillments (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    order_id CHAR(36) NOT NULL,
    fulfillment_number VARCHAR(40) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fulfillments_tenant_number (tenant_id, fulfillment_number),
    KEY idx_fulfillments_tenant_status (tenant_id, status),
    KEY idx_fulfillments_order (tenant_id, order_id),
    CONSTRAINT fk_fulfillments_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_fulfillments_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_fulfillments_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_fulfillments_status CHECK (status IN (
        'CREATED', 'PICKING', 'PICKED', 'PACKING', 'PACKED', 'DISPATCHED', 'CANCELLED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fulfillment_items (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    fulfillment_id CHAR(36) NOT NULL,
    order_item_id CHAR(36) NOT NULL,
    sku_id CHAR(36) NOT NULL,
    warehouse_id CHAR(36) NOT NULL,
    requested_quantity INT NOT NULL,
    picked_quantity INT NOT NULL,
    packed_quantity INT NOT NULL,
    dispatched_quantity INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_fulfillment_items_fulfillment (fulfillment_id),
    KEY idx_fulfillment_items_order_item (tenant_id, order_item_id),
    KEY idx_fulfillment_items_warehouse (tenant_id, warehouse_id),
    CONSTRAINT fk_fulfillment_items_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_fulfillment_items_fulfillment FOREIGN KEY (fulfillment_id) REFERENCES fulfillments (id),
    CONSTRAINT fk_fulfillment_items_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (id),
    CONSTRAINT fk_fulfillment_items_sku FOREIGN KEY (sku_id) REFERENCES skus (id),
    CONSTRAINT fk_fulfillment_items_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT chk_fulfillment_items_requested CHECK (requested_quantity > 0),
    CONSTRAINT chk_fulfillment_items_picked CHECK (picked_quantity >= 0),
    CONSTRAINT chk_fulfillment_items_packed CHECK (packed_quantity >= 0),
    CONSTRAINT chk_fulfillment_items_dispatched CHECK (dispatched_quantity >= 0),
    CONSTRAINT chk_fulfillment_items_picked_leq CHECK (picked_quantity <= requested_quantity),
    CONSTRAINT chk_fulfillment_items_packed_leq CHECK (packed_quantity <= picked_quantity),
    CONSTRAINT chk_fulfillment_items_dispatched_leq CHECK (dispatched_quantity <= packed_quantity)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE pick_tasks (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    fulfillment_id CHAR(36) NOT NULL,
    fulfillment_item_id CHAR(36) NOT NULL,
    warehouse_id CHAR(36) NOT NULL,
    sku_id CHAR(36) NOT NULL,
    requested_quantity INT NOT NULL,
    picked_quantity INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    assigned_user_id CHAR(36) NULL,
    completed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_pick_tasks_fulfillment (fulfillment_id),
    KEY idx_pick_tasks_warehouse (tenant_id, warehouse_id, status),
    CONSTRAINT fk_pick_tasks_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_pick_tasks_fulfillment FOREIGN KEY (fulfillment_id) REFERENCES fulfillments (id),
    CONSTRAINT fk_pick_tasks_item FOREIGN KEY (fulfillment_item_id) REFERENCES fulfillment_items (id),
    CONSTRAINT fk_pick_tasks_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_pick_tasks_sku FOREIGN KEY (sku_id) REFERENCES skus (id),
    CONSTRAINT chk_pick_tasks_requested CHECK (requested_quantity > 0),
    CONSTRAINT chk_pick_tasks_picked CHECK (picked_quantity >= 0 AND picked_quantity <= requested_quantity),
    CONSTRAINT chk_pick_tasks_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'SHORT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE packages (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    fulfillment_id CHAR(36) NOT NULL,
    package_reference VARCHAR(40) NOT NULL,
    weight_kg DECIMAL(10, 3) NULL,
    length_cm DECIMAL(10, 2) NULL,
    width_cm DECIMAL(10, 2) NULL,
    height_cm DECIMAL(10, 2) NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_packages_fulfillment_ref (fulfillment_id, package_reference),
    KEY idx_packages_fulfillment (fulfillment_id),
    CONSTRAINT fk_packages_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_packages_fulfillment FOREIGN KEY (fulfillment_id) REFERENCES fulfillments (id),
    CONSTRAINT chk_packages_status CHECK (status IN ('OPEN', 'PACKED', 'DISPATCHED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE package_items (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    package_id CHAR(36) NOT NULL,
    fulfillment_item_id CHAR(36) NOT NULL,
    quantity INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_package_items_pkg_item (package_id, fulfillment_item_id),
    KEY idx_package_items_fulfillment_item (fulfillment_item_id),
    CONSTRAINT fk_package_items_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_package_items_package FOREIGN KEY (package_id) REFERENCES packages (id),
    CONSTRAINT fk_package_items_fulfillment_item FOREIGN KEY (fulfillment_item_id) REFERENCES fulfillment_items (id),
    CONSTRAINT chk_package_items_quantity CHECK (quantity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE shipments (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    fulfillment_id CHAR(36) NOT NULL,
    package_id CHAR(36) NOT NULL,
    shipment_reference VARCHAR(40) NOT NULL,
    carrier_name VARCHAR(120) NULL,
    tracking_number VARCHAR(120) NULL,
    status VARCHAR(32) NOT NULL,
    dispatched_at TIMESTAMP(6) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shipments_package (package_id),
    UNIQUE KEY uk_shipments_tenant_ref (tenant_id, shipment_reference),
    KEY idx_shipments_fulfillment (fulfillment_id),
    CONSTRAINT fk_shipments_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_shipments_fulfillment FOREIGN KEY (fulfillment_id) REFERENCES fulfillments (id),
    CONSTRAINT fk_shipments_package FOREIGN KEY (package_id) REFERENCES packages (id),
    CONSTRAINT chk_shipments_status CHECK (status IN ('DISPATCHED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fulfillment_status_history (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    fulfillment_id CHAR(36) NOT NULL,
    previous_status VARCHAR(32) NULL,
    new_status VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NULL,
    performed_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_fulfillment_history (fulfillment_id, created_at),
    CONSTRAINT fk_fulfillment_history_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_fulfillment_history_fulfillment FOREIGN KEY (fulfillment_id) REFERENCES fulfillments (id),
    CONSTRAINT fk_fulfillment_history_user FOREIGN KEY (performed_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
