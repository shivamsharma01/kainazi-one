-- Optimistic concurrency for the sales-order aggregate (confirm/cancel races).
ALTER TABLE orders
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
