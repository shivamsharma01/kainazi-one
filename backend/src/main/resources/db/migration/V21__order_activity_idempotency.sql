-- New-flow only: discard any activity rows from earlier code (invalid JSON / duplicate shapes).
DELETE FROM order_activity_events;

-- Every event carries a tenant-unique idempotency key (caller-supplied for dedupe, else UUID).
ALTER TABLE order_activity_events
    ADD COLUMN idempotency_key VARCHAR(160) NOT NULL AFTER metadata_json;

CREATE UNIQUE INDEX uk_order_activity_tenant_idempotency
    ON order_activity_events (tenant_id, idempotency_key);
