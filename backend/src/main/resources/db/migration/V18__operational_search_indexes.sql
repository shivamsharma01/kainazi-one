-- Support tenant-scoped warehouse EXISTS filters on order lines before pagination,
-- and AWB / tracking list search on shipments (Assignment K).
-- shipments (tenant_id, booking_status) already indexed as idx_shipments_booking_status (V9).
-- fulfillment_items (tenant_id, warehouse_id) already indexed as idx_fulfillment_items_warehouse (V7).

CREATE INDEX idx_order_items_tenant_warehouse ON order_items (tenant_id, warehouse_id);

CREATE INDEX idx_shipments_tenant_tracking ON shipments (tenant_id, tracking_number);
