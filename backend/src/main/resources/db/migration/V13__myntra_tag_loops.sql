-- Myntra Bulk Order Tag Loops workbook workflow (seller file import; no Myntra upload API).
-- Bytes for source/template/generated/reupload files live in LabelStorage under (tenant, storage_key).

ALTER TABLE marketplace_sync_operations DROP CHECK chk_mkt_sync_operation;
ALTER TABLE marketplace_sync_operations
    ADD CONSTRAINT chk_mkt_sync_operation CHECK (operation_type IN (
        'ORDER_IMPORT',
        'ORDER_ACKNOWLEDGEMENT',
        'INVENTORY_SYNC',
        'FULFILLMENT_SYNC',
        'SHIPMENT_SYNC',
        'RETURN_SYNC',
        'RECONCILIATION',
        'AUTH_REFRESH',
        'CATALOG_SYNC',
        'ORDER_CANCELLATION',
        'DOCUMENT_FETCH',
        'SIMULATOR_ACTION',
        'TAG_LOOP_WORKBOOK'
    ));

CREATE TABLE myntra_tag_loop_templates (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_checksum CHAR(64) NOT NULL,
    byte_size BIGINT NOT NULL,
    storage_key VARCHAR(160) NOT NULL,
    header_fingerprint VARCHAR(512) NOT NULL,
    sheet_name VARCHAR(120) NOT NULL,
    header_row_index INT NOT NULL,
    pack_log_col INT NOT NULL,
    sku_col INT NOT NULL,
    tag_loop_col INT NOT NULL,
    active TINYINT(1) NOT NULL DEFAULT 1,
    created_by_user_id CHAR(36) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_myntra_tag_tpl_checksum (tenant_id, channel_connection_id, content_checksum),
    KEY idx_myntra_tag_tpl_active (tenant_id, channel_connection_id, active, created_at),
    CONSTRAINT fk_myntra_tag_tpl_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_tag_tpl_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT chk_myntra_tag_tpl_size CHECK (byte_size >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE myntra_tag_loop_jobs (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    status VARCHAR(32) NOT NULL,
    source_filename VARCHAR(255) NULL,
    source_checksum CHAR(64) NULL,
    source_byte_size BIGINT NULL,
    source_storage_key VARCHAR(160) NULL,
    source_sheet_name VARCHAR(120) NULL,
    source_header_row_index INT NULL,
    source_pack_log_col INT NULL,
    source_sku_col INT NULL,
    template_id CHAR(36) NULL,
    template_checksum CHAR(64) NULL,
    template_header_fingerprint VARCHAR(512) NULL,
    start_tag_loop VARCHAR(120) NULL,
    sequence_rule VARCHAR(64) NOT NULL DEFAULT 'SELLER_CONFIRMED_CONSECUTIVE',
    generated_storage_key VARCHAR(160) NULL,
    generated_checksum CHAR(64) NULL,
    generated_byte_size BIGINT NULL,
    reupload_storage_key VARCHAR(160) NULL,
    reupload_checksum CHAR(64) NULL,
    reupload_match TINYINT(1) NULL,
    source_row_count INT NOT NULL DEFAULT 0,
    eligible_row_count INT NOT NULL DEFAULT 0,
    rejected_row_count INT NOT NULL DEFAULT 0,
    warning_count INT NOT NULL DEFAULT 0,
    processing_lock_token CHAR(36) NULL,
    processing_locked_at TIMESTAMP(6) NULL,
    created_by_user_id CHAR(36) NULL,
    confirmed_by_user_id CHAR(36) NULL,
    confirmed_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_myntra_tag_job_conn (tenant_id, channel_connection_id, created_at),
    KEY idx_myntra_tag_job_status (tenant_id, channel_connection_id, status),
    KEY idx_myntra_tag_job_source (tenant_id, channel_connection_id, source_checksum),
    CONSTRAINT fk_myntra_tag_job_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_tag_job_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_myntra_tag_job_template FOREIGN KEY (template_id) REFERENCES myntra_tag_loop_templates (id),
    CONSTRAINT chk_myntra_tag_job_status CHECK (status IN (
        'CREATED',
        'SOURCE_LOADED',
        'TEMPLATE_READY',
        'RECONCILED',
        'ASSIGNED',
        'GENERATED',
        'REUPLOAD_VALIDATED',
        'COMPLETED',
        'FAILED'
    )),
    CONSTRAINT chk_myntra_tag_job_counts CHECK (
        source_row_count >= 0 AND eligible_row_count >= 0 AND rejected_row_count >= 0 AND warning_count >= 0
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE myntra_tag_loop_rows (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    job_id CHAR(36) NOT NULL,
    source_row_number INT NOT NULL,
    pack_log_id VARCHAR(160) NULL,
    sku_code VARCHAR(160) NULL,
    proposed_tag_loop VARCHAR(120) NULL,
    assigned_tag_loop VARCHAR(120) NULL,
    row_status VARCHAR(32) NOT NULL,
    issue_code VARCHAR(64) NULL,
    issue_message VARCHAR(500) NULL,
    source_cells_json TEXT NULL,
    seller_edited TINYINT(1) NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_myntra_tag_row_source (job_id, source_row_number),
    KEY idx_myntra_tag_row_job (tenant_id, job_id, row_status),
    KEY idx_myntra_tag_row_pack (tenant_id, job_id, pack_log_id),
    CONSTRAINT fk_myntra_tag_row_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_tag_row_job FOREIGN KEY (job_id) REFERENCES myntra_tag_loop_jobs (id),
    CONSTRAINT chk_myntra_tag_row_status CHECK (row_status IN (
        'PENDING',
        'ELIGIBLE',
        'REJECTED',
        'WARNING',
        'ASSIGNED',
        'EXCLUDED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE myntra_tag_loop_assignments (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    tag_loop_value VARCHAR(120) NOT NULL,
    pack_log_id VARCHAR(160) NULL,
    job_id CHAR(36) NOT NULL,
    row_id CHAR(36) NOT NULL,
    assigned_at TIMESTAMP(6) NOT NULL,
    assigned_by_user_id CHAR(36) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_myntra_tag_assigned_value (tenant_id, channel_connection_id, tag_loop_value),
    KEY idx_myntra_tag_assigned_job (tenant_id, job_id),
    CONSTRAINT fk_myntra_tag_assigned_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_tag_assigned_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_myntra_tag_assigned_job FOREIGN KEY (job_id) REFERENCES myntra_tag_loop_jobs (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE myntra_tag_loop_audit_events (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    job_id CHAR(36) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    actor_user_id CHAR(36) NULL,
    detail_json TEXT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_myntra_tag_audit_job (tenant_id, job_id, created_at),
    CONSTRAINT fk_myntra_tag_audit_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_tag_audit_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_myntra_tag_audit_job FOREIGN KEY (job_id) REFERENCES myntra_tag_loop_jobs (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
