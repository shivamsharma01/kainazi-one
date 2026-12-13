-- Assignment Q1: allow requested_quantity = 0 after a full short-pick clamp so the
-- unpicked wave can free outstanding quantity without violating the legacy > 0 check.
ALTER TABLE fulfillment_items DROP CHECK chk_fulfillment_items_requested;
ALTER TABLE fulfillment_items
    ADD CONSTRAINT chk_fulfillment_items_requested CHECK (requested_quantity >= 0);
