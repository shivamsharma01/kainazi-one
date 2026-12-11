-- Extend existing shipments for courier booking without a parallel shipment table.
ALTER TABLE shipments DROP CHECK chk_shipments_status;
ALTER TABLE shipments
    ADD COLUMN booking_status VARCHAR(32) NOT NULL DEFAULT 'NOT_BOOKED' AFTER status,
    ADD COLUMN courier_config_id CHAR(36) NULL AFTER booking_status,
    ADD COLUMN provider_code VARCHAR(32) NULL AFTER courier_config_id,
    ADD COLUMN provider_booking_reference VARCHAR(120) NULL AFTER provider_code,
    ADD COLUMN booked_at TIMESTAMP(6) NULL AFTER provider_booking_reference,
    ADD COLUMN booking_error VARCHAR(500) NULL AFTER booked_at,
    ADD COLUMN updated_at TIMESTAMP(6) NULL AFTER created_at;

UPDATE shipments SET updated_at = created_at WHERE updated_at IS NULL;

ALTER TABLE shipments
    MODIFY COLUMN updated_at TIMESTAMP(6) NOT NULL;

ALTER TABLE shipments
    ADD CONSTRAINT chk_shipments_status CHECK (status IN (
        'DISPATCHED',
        'BOOKED',
        'IN_TRANSIT',
        'OUT_FOR_DELIVERY',
        'DELIVERED',
        'DELIVERY_FAILED',
        'RETURN_TO_ORIGIN',
        'CANCELLED'
    )),
    ADD CONSTRAINT chk_shipments_booking_status CHECK (booking_status IN (
        'NOT_BOOKED',
        'PENDING',
        'BOOKED',
        'FAILED',
        'CANCELLED'
    )),
    ADD KEY idx_shipments_booking_status (tenant_id, booking_status),
    ADD KEY idx_shipments_courier_config (tenant_id, courier_config_id);

CREATE TABLE courier_configurations (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    provider_code VARCHAR(32) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    status VARCHAR(32) NOT NULL,
    environment VARCHAR(32) NOT NULL,
    capabilities_json VARCHAR(500) NOT NULL,
    credentials_ciphertext TEXT NULL,
    credentials_configured TINYINT(1) NOT NULL,
    created_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_courier_configs_tenant_provider_env (tenant_id, provider_code, environment),
    KEY idx_courier_configs_tenant_status (tenant_id, status),
    CONSTRAINT fk_courier_configs_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_courier_configs_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_courier_configs_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_courier_configs_environment CHECK (environment IN ('TEST', 'PRODUCTION')),
    CONSTRAINT chk_courier_configs_provider CHECK (provider_code IN ('MANUAL', 'MOCK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE shipments
    ADD CONSTRAINT fk_shipments_courier_config FOREIGN KEY (courier_config_id) REFERENCES courier_configurations (id);

CREATE TABLE shipment_labels (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    shipment_id CHAR(36) NOT NULL,
    content_type VARCHAR(80) NOT NULL,
    file_name VARCHAR(160) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    byte_size INT NOT NULL,
    provider_code VARCHAR(32) NULL,
    created_by_user_id CHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shipment_labels_storage_key (tenant_id, storage_key),
    KEY idx_shipment_labels_shipment (tenant_id, shipment_id),
    CONSTRAINT fk_shipment_labels_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_shipment_labels_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT fk_shipment_labels_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_shipment_labels_size CHECK (byte_size > 0 AND byte_size <= 5242880),
    CONSTRAINT chk_shipment_labels_type CHECK (content_type IN ('application/pdf'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE shipment_tracking_events (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    shipment_id CHAR(36) NOT NULL,
    provider_event_id VARCHAR(120) NULL,
    provider_status VARCHAR(80) NULL,
    status VARCHAR(32) NOT NULL,
    description VARCHAR(500) NULL,
    location VARCHAR(160) NULL,
    event_at TIMESTAMP(6) NOT NULL,
    received_at TIMESTAMP(6) NOT NULL,
    source VARCHAR(32) NOT NULL,
    created_by_user_id CHAR(36) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tracking_provider_event (tenant_id, shipment_id, provider_event_id),
    KEY idx_tracking_shipment (tenant_id, shipment_id, event_at),
    CONSTRAINT fk_tracking_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_tracking_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT fk_tracking_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_tracking_status CHECK (status IN (
        'LABEL_CREATED',
        'BOOKED',
        'PICKED_UP',
        'IN_TRANSIT',
        'OUT_FOR_DELIVERY',
        'DELIVERED',
        'DELIVERY_FAILED',
        'RETURN_TO_ORIGIN',
        'CANCELLED',
        'UNKNOWN'
    )),
    CONSTRAINT chk_tracking_source CHECK (source IN ('MANUAL', 'API', 'WEBHOOK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE shipping_provider_requests (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    shipment_id CHAR(36) NOT NULL,
    courier_config_id CHAR(36) NULL,
    provider_code VARCHAR(32) NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    request_payload VARCHAR(2000) NULL,
    response_payload VARCHAR(2000) NULL,
    success TINYINT(1) NOT NULL,
    error_message VARCHAR(500) NULL,
    attempt_count INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shipping_provider_idempotency (tenant_id, operation, idempotency_key),
    KEY idx_shipping_provider_shipment (tenant_id, shipment_id),
    CONSTRAINT fk_shipping_provider_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_shipping_provider_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
    CONSTRAINT chk_shipping_provider_operation CHECK (operation IN (
        'BOOK', 'CANCEL', 'LABEL', 'TRACK'
    )),
    CONSTRAINT chk_shipping_provider_attempts CHECK (attempt_count >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
