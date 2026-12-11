-- Marketplace integration foundation: credentials on channel_connections + sync/event tables.
-- Reuses channel_connections as marketplace seller accounts (no parallel account table).

ALTER TABLE channel_connections DROP CHECK chk_channel_connections_type;
ALTER TABLE channel_connections
    ADD CONSTRAINT chk_channel_connections_type CHECK (channel_type IN (
        'MYNTRA', 'AMAZON', 'FLIPKART', 'MOCK'
    ));

ALTER TABLE channel_connections
    ADD COLUMN auth_type VARCHAR(32) NOT NULL DEFAULT 'NONE' AFTER status,
    ADD COLUMN auth_status VARCHAR(32) NOT NULL DEFAULT 'NOT_CONFIGURED' AFTER auth_type,
    ADD COLUMN credentials_ciphertext TEXT NULL AFTER auth_status,
    ADD COLUMN credentials_configured TINYINT(1) NOT NULL DEFAULT 0 AFTER credentials_ciphertext,
    ADD COLUMN token_expires_at TIMESTAMP(6) NULL AFTER credentials_configured,
    ADD COLUMN last_auth_at TIMESTAMP(6) NULL AFTER token_expires_at,
    ADD COLUMN last_sync_at TIMESTAMP(6) NULL AFTER last_auth_at,
    ADD COLUMN sync_health VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN' AFTER last_sync_at,
    ADD COLUMN integration_version VARCHAR(40) NULL AFTER sync_health;

ALTER TABLE channel_connections
    ADD CONSTRAINT chk_channel_auth_type CHECK (auth_type IN (
        'NONE', 'API_KEY', 'TOKEN', 'OAUTH2', 'BASIC'
    )),
    ADD CONSTRAINT chk_channel_auth_status CHECK (auth_status IN (
        'NOT_CONFIGURED', 'CONFIGURED', 'EXPIRED', 'INVALID', 'HEALTHY'
    )),
    ADD CONSTRAINT chk_channel_sync_health CHECK (sync_health IN (
        'UNKNOWN', 'HEALTHY', 'DEGRADED', 'FAILING'
    ));

CREATE TABLE marketplace_sync_operations (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    marketplace_code VARCHAR(32) NOT NULL,
    operation_type VARCHAR(32) NOT NULL,
    direction VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    correlation_id VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(160) NOT NULL,
    attempt_count INT NOT NULL,
    started_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    last_error_code VARCHAR(80) NULL,
    last_error_message VARCHAR(500) NULL,
    result_summary VARCHAR(500) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mkt_sync_idempotency (tenant_id, idempotency_key),
    KEY idx_mkt_sync_connection (tenant_id, channel_connection_id, created_at),
    KEY idx_mkt_sync_status (tenant_id, status, created_at),
    CONSTRAINT fk_mkt_sync_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_mkt_sync_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT chk_mkt_sync_direction CHECK (direction IN ('INBOUND', 'OUTBOUND')),
    CONSTRAINT chk_mkt_sync_status CHECK (status IN (
        'PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'RETRY_SCHEDULED', 'CANCELLED'
    )),
    CONSTRAINT chk_mkt_sync_operation CHECK (operation_type IN (
        'ORDER_IMPORT',
        'ORDER_ACKNOWLEDGEMENT',
        'INVENTORY_SYNC',
        'FULFILLMENT_SYNC',
        'SHIPMENT_SYNC',
        'RETURN_SYNC',
        'RECONCILIATION',
        'AUTH_REFRESH'
    )),
    CONSTRAINT chk_mkt_sync_attempts CHECK (attempt_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE marketplace_sync_attempts (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    sync_operation_id CHAR(36) NOT NULL,
    attempt_number INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    started_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6) NULL,
    error_code VARCHAR(80) NULL,
    error_message VARCHAR(500) NULL,
    response_summary VARCHAR(500) NULL,
    PRIMARY KEY (id),
    KEY idx_mkt_attempt_op (tenant_id, sync_operation_id, attempt_number),
    CONSTRAINT fk_mkt_attempt_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_mkt_attempt_op FOREIGN KEY (sync_operation_id) REFERENCES marketplace_sync_operations (id),
    CONSTRAINT chk_mkt_attempt_status CHECK (status IN (
        'PROCESSING', 'SUCCEEDED', 'FAILED', 'RETRY_SCHEDULED'
    )),
    CONSTRAINT chk_mkt_attempt_number CHECK (attempt_number >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE marketplace_inbound_events (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    marketplace_code VARCHAR(32) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    external_event_id VARCHAR(160) NULL,
    external_resource_id VARCHAR(160) NULL,
    received_at TIMESTAMP(6) NOT NULL,
    processing_status VARCHAR(32) NOT NULL,
    payload_digest VARCHAR(64) NULL,
    sanitized_payload VARCHAR(4000) NULL,
    processing_error VARCHAR(500) NULL,
    sync_operation_id CHAR(36) NULL,
    processed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mkt_event_external (tenant_id, channel_connection_id, external_event_id),
    KEY idx_mkt_event_status (tenant_id, processing_status, received_at),
    KEY idx_mkt_event_connection (tenant_id, channel_connection_id, received_at),
    CONSTRAINT fk_mkt_event_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_mkt_event_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_mkt_event_sync FOREIGN KEY (sync_operation_id) REFERENCES marketplace_sync_operations (id),
    CONSTRAINT chk_mkt_event_status CHECK (processing_status IN (
        'RECEIVED', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'DUPLICATE', 'IGNORED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
