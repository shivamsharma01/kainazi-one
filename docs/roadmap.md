# Kainazi One delivery roadmap

This roadmap records the planned build order. Completed items are in the repository. Later phases are intent only and are not implemented yet.

## Phase 1 – Platform foundation

**Status:** Completed

- Identity & Tenant Management
- Channel Management
- Product & SKU Management

## Phase 2 – Inventory foundation

**Status:** Completed

- Warehouse Management
- Inventory Management (balances, immutable movements, reservation foundation)

## Phase 3 – Order operations

**Status:** In progress

Completed:

- Order Management Core (unified order model, lifecycle, inventory reservation on confirm, bulk actions)

Next:

- Marketplace order ingestion / channel adapters
- Order-driven stock deduction at fulfilment
- Batch management
- Consolidated picklists
- Channel inventory mapping / marketplace stock sync

## Phase 4 – Fulfillment

- Packing
- Invoice generation/retrieval
- Shipping label generation/retrieval
- Shipment tracking
- Bulk fulfilment operations

## Phase 5 – Post-order operations

- Cancellations
- Customer returns
- RTO/RTV
- Return updates
- Reconciliation

## Phase 6 – Operational readiness

- Dashboard and reporting
- Integration monitoring
- Automatic retries
- Error handling
- Audit logs
