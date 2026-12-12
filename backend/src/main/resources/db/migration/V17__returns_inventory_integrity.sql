-- Assignment I: return aggregate concurrency, RTO uniqueness, inventory write-off + movement idempotency.

ALTER TABLE returns
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- One active RTO identity per shipment (NULL for non-RTO rows; MySQL allows multiple NULLs in UNIQUE).
ALTER TABLE returns
    ADD COLUMN rto_shipment_key CHAR(36)
        GENERATED ALWAYS AS (CASE WHEN return_type = 'RTO' THEN shipment_id ELSE NULL END) STORED;

CREATE UNIQUE INDEX uk_returns_rto_shipment ON returns (tenant_id, rto_shipment_key);

ALTER TABLE return_items
    ADD CONSTRAINT chk_return_items_inspect_sum
        CHECK (accepted_quantity + rejected_quantity <= received_quantity);

ALTER TABLE inventory_movements DROP CHECK chk_inventory_movements_type;
ALTER TABLE inventory_movements
    ADD CONSTRAINT chk_inventory_movements_type CHECK (movement_type IN (
        'OPENING_STOCK',
        'STOCK_IN',
        'STOCK_OUT',
        'ADJUSTMENT_IN',
        'ADJUSTMENT_OUT',
        'RESERVATION',
        'RESERVATION_RELEASE',
        'ORDER_DEDUCTION',
        'CUSTOMER_RETURN',
        'RTO_RESTOCK',
        'WRITE_OFF'
    ));

-- Idempotency for return restock / write-off (stable per return-item or write-off key).
-- Manual STOCK_IN/OUT/ADJUSTMENT and ORDER_DEDUCTION are intentionally excluded:
-- repeated manual receipts are legitimate; dispatch may record multiple deductions per package.
ALTER TABLE inventory_movements
    ADD COLUMN idempotency_key VARCHAR(200)
        GENERATED ALWAYS AS (
            CASE
                WHEN movement_type IN ('CUSTOMER_RETURN', 'RTO_RESTOCK', 'WRITE_OFF')
                     AND reference_id IS NOT NULL AND reference_id <> ''
                THEN CONCAT(movement_type, ':', reference_id)
                ELSE NULL
            END
        ) STORED;

CREATE UNIQUE INDEX uk_inventory_movements_idempotency
    ON inventory_movements (tenant_id, idempotency_key);
