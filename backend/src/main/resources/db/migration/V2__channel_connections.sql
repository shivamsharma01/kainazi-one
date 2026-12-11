CREATE TABLE channel_connections (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_type VARCHAR(32) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    external_account_id VARCHAR(120) NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_channel_connections_tenant (tenant_id, created_at),
    UNIQUE KEY uk_channel_connections_account (tenant_id, channel_type, external_account_id),
    CONSTRAINT fk_channel_connections_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT chk_channel_connections_type CHECK (channel_type IN ('MYNTRA', 'AMAZON', 'FLIPKART')),
    CONSTRAINT chk_channel_connections_status CHECK (status IN ('PENDING', 'ACTIVE', 'INACTIVE', 'ERROR'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
