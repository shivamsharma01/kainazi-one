-- Myntra PPMP V4 integration support.
-- Reuses channel_connections (MYNTRA) for seller accounts and encrypted credentials, and the
-- marketplace sync/inbound-event tables. No parallel business tables: order/packet link tables hold
-- only external references, and document bytes live in LabelStorage.

-- 1. Extend sync operation types used by the Myntra adapter.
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
        'SIMULATOR_ACTION'
    ));

-- 2. Internal order <-> Myntra sellerOrderId link (explicitly created; never auto-created from callbacks).
CREATE TABLE myntra_order_links (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    order_id CHAR(36) NOT NULL,
    seller_order_id VARCHAR(120) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_myntra_link_seller_order (tenant_id, channel_connection_id, seller_order_id),
    UNIQUE KEY uk_myntra_link_order (tenant_id, channel_connection_id, order_id),
    KEY idx_myntra_link_order (tenant_id, order_id),
    CONSTRAINT fk_myntra_link_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_link_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_myntra_link_order FOREIGN KEY (order_id) REFERENCES orders (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Packet references. status is OUR lifecycle marker, not a Myntra status vocabulary.
CREATE TABLE myntra_packet_refs (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    order_id CHAR(36) NULL,
    packet_id VARCHAR(120) NOT NULL,
    tracking_number VARCHAR(120) NULL,
    status VARCHAR(32) NOT NULL,
    raw_summary VARCHAR(2000) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_myntra_packet (tenant_id, channel_connection_id, packet_id),
    KEY idx_myntra_packet_tracking (tenant_id, channel_connection_id, tracking_number),
    KEY idx_myntra_packet_order (tenant_id, order_id),
    CONSTRAINT fk_myntra_packet_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_packet_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT fk_myntra_packet_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT chk_myntra_packet_status CHECK (status IN (
        'REGISTERED', 'FETCHED', 'READY_TO_SHIP', 'DOCUMENTS_FETCHED'
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Document metadata. Bytes are stored via LabelStorage under (tenant, storage_key).
CREATE TABLE myntra_documents (
    id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    packet_id VARCHAR(120) NOT NULL,
    doc_type VARCHAR(32) NOT NULL,
    storage_key VARCHAR(160) NOT NULL,
    content_type VARCHAR(120) NULL,
    byte_size BIGINT NOT NULL,
    checksum CHAR(64) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_myntra_doc_packet (tenant_id, channel_connection_id, packet_id, doc_type, created_at),
    CONSTRAINT fk_myntra_doc_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_myntra_doc_connection FOREIGN KEY (channel_connection_id) REFERENCES channel_connections (id),
    CONSTRAINT chk_myntra_doc_type CHECK (doc_type IN ('INVOICE', 'SHIPPING_LABEL')),
    CONSTRAINT chk_myntra_doc_size CHECK (byte_size >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Full raw callback bodies. Event schemas are not in the workbook, so the complete body is kept
-- verbatim next to the (4000-char truncated) marketplace_inbound_events row for later mapping work.
CREATE TABLE myntra_callback_payloads (
    inbound_event_id CHAR(36) NOT NULL,
    tenant_id CHAR(36) NOT NULL,
    channel_connection_id CHAR(36) NOT NULL,
    content_type VARCHAR(120) NULL,
    raw_body MEDIUMTEXT NOT NULL,
    byte_size INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (inbound_event_id),
    KEY idx_myntra_cb_connection (tenant_id, channel_connection_id, created_at),
    CONSTRAINT fk_myntra_cb_event FOREIGN KEY (inbound_event_id) REFERENCES marketplace_inbound_events (id),
    CONSTRAINT fk_myntra_cb_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
