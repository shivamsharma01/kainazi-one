-- Assignment H: marketplace sync leases, exception dedupe keys, shipping booking versioning.

ALTER TABLE marketplace_sync_operations
    ADD COLUMN processing_lease_expires_at TIMESTAMP(6) NULL,
    ADD COLUMN processing_owner VARCHAR(80) NULL;

ALTER TABLE order_exceptions
    ADD COLUMN source_reference VARCHAR(160) NULL;

CREATE INDEX idx_order_exceptions_source_ref
    ON order_exceptions (tenant_id, source_reference, status);

ALTER TABLE shipments
    ADD COLUMN booking_version INT NOT NULL DEFAULT 0;

ALTER TABLE shipment_labels
    ADD COLUMN booking_version INT NOT NULL DEFAULT 0;

CREATE INDEX idx_shipment_labels_booking_version
    ON shipment_labels (tenant_id, shipment_id, booking_version);
