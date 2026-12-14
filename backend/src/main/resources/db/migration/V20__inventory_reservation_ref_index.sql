-- Speeds listActiveReservationsForReference / releaseAllForReference lookups by
-- (tenant_id, reference_id, status). Predicated on real InventoryService query shapes.
CREATE INDEX idx_inventory_reservations_tenant_ref_status
    ON inventory_reservations (tenant_id, reference_id, status);
