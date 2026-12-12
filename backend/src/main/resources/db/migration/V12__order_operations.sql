-- Phase 6: order operations — SLA, external line ids, activity, exceptions, fulfillment batches.

ALTER TABLE orders
    ADD COLUMN sla_deadline TIMESTAMP(6) NULL AFTER notes;

CREATE INDEX idx_orders_tenant_sla ON orders (tenant_id, sla_deadline);

ALTER TABLE order_items
    ADD COLUMN external_line_id VARCHAR(120) NULL AFTER product_name;

CREATE TABLE order_activity_events (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    order_id CHAR(36) NULL,
    event_type VARCHAR(64) NOT NULL,
    actor_user_id CHAR(36) NULL,
    metadata_json VARCHAR(2000) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_order_activity_order (tenant_id, order_id, created_at),
    KEY idx_order_activity_tenant_created (tenant_id, created_at),
    CONSTRAINT fk_order_activity_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_order_activity_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_activity_user FOREIGN KEY (actor_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_exceptions (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    order_id CHAR(36) NULL,
    channel_connection_id CHAR(36) NULL,
    exception_type VARCHAR(64) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    resolved_at TIMESTAMP(6) NULL,
    resolved_by_user_id CHAR(36) NULL,
    PRIMARY KEY (id),
    KEY idx_order_exceptions_tenant_status (tenant_id, status, created_at),
    KEY idx_order_exceptions_order (tenant_id, order_id),
    CONSTRAINT fk_order_exceptions_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_order_exceptions_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_order_exceptions_channel FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_order_exceptions_resolver FOREIGN KEY (resolved_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_order_exceptions_status CHECK (status IN ('OPEN', 'RESOLVED')),
    CONSTRAINT chk_order_exceptions_type CHECK (exception_type IN (
        'UNMAPPED_SKU',
        'UNMAPPED_WAREHOUSE',
        'INVALID_PAYLOAD',
        'DUPLICATE_EXTERNAL_ORDER',
        'INVENTORY_UNAVAILABLE',
        'ORDER_ON_HOLD',
        'FULFILLMENT_FAILED',
        'MARKETPLACE_SYNC_FAILED',
        'AMBIGUOUS_MARKETPLACE_RESULT',
        'OTHER'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_exception_history (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    exception_id CHAR(36) NOT NULL,
    from_status VARCHAR(32) NULL,
    to_status VARCHAR(32) NOT NULL,
    note VARCHAR(1000) NULL,
    actor_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_order_exception_history_ex (exception_id, created_at),
    CONSTRAINT fk_order_exception_history_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_order_exception_history_ex FOREIGN KEY (exception_id) REFERENCES order_exceptions (id),
    CONSTRAINT fk_order_exception_history_user FOREIGN KEY (actor_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fulfillment_batches (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    batch_number VARCHAR(40) NOT NULL,
    warehouse_id CHAR(36) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fulfillment_batches_tenant_number (tenant_id, batch_number),
    KEY idx_fulfillment_batches_tenant_status (tenant_id, status),
    KEY idx_fulfillment_batches_warehouse (tenant_id, warehouse_id),
    CONSTRAINT fk_fulfillment_batches_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_fulfillment_batches_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id),
    CONSTRAINT fk_fulfillment_batches_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_fulfillment_batches_status CHECK (status IN ('OPEN', 'PROCESSING', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fulfillment_batch_orders (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    batch_id CHAR(36) NOT NULL,
    order_id CHAR(36) NOT NULL,
    added_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fulfillment_batch_orders_batch_order (batch_id, order_id),
    KEY idx_fulfillment_batch_orders_order (tenant_id, order_id),
    CONSTRAINT fk_fulfillment_batch_orders_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_fulfillment_batch_orders_batch FOREIGN KEY (batch_id) REFERENCES fulfillment_batches (id),
    CONSTRAINT fk_fulfillment_batch_orders_order FOREIGN KEY (order_id) REFERENCES orders (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
