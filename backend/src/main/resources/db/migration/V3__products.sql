CREATE TABLE products (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    name VARCHAR(160) NOT NULL,
    description VARCHAR(1000) NULL,
    brand VARCHAR(120) NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_products_tenant_name (tenant_id, name),
    CONSTRAINT fk_products_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT chk_products_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE skus (
    id CHAR(36) NOT NULL,
    product_id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    seller_sku_code VARCHAR(80) NOT NULL,
    barcode VARCHAR(80) NULL,
    variant_attributes VARCHAR(255) NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_skus_tenant_code (tenant_id, seller_sku_code),
    KEY idx_skus_product (product_id),
    KEY idx_skus_tenant_code (tenant_id, seller_sku_code),
    CONSTRAINT fk_skus_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_skus_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT chk_skus_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE channel_sku_mappings (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    sku_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    external_product_id VARCHAR(120) NULL,
    external_sku_id VARCHAR(120) NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_channel_sku_mappings_external (channel_connection_id, external_sku_id),
    KEY idx_channel_sku_mappings_sku (sku_id),
    KEY idx_channel_sku_mappings_tenant (tenant_id),
    CONSTRAINT fk_channel_sku_mappings_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_channel_sku_mappings_sku FOREIGN KEY (sku_id) REFERENCES skus (id),
    CONSTRAINT fk_channel_sku_mappings_channel FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT chk_channel_sku_mappings_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
