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

**Status:** Completed

- Order Management Core (unified order model, lifecycle, inventory reservation on confirm, bulk actions)

## Phase 4 – Fulfillment

**Status:** In progress

Completed:

- Fulfillment Core (pick, pack, dispatch, reservation consumption / on-hand deduction)
- Returns & RTO Management (customer returns, RTO, inspection, disposition, restock)
- Shipping & Courier Integration Foundation (provider abstraction, MANUAL/MOCK, booking, labels, tracking)

Next:

- Marketplace order ingestion / channel adapters
- Batch management and consolidated picklists
- Invoice generation/retrieval
- Production courier adapters (official API contracts + credentials)
- Channel inventory mapping / marketplace stock sync

## Phase 5 – Post-order operations

- Cancellations refinements
- Refund processing
- Marketplace return synchronization
- RTV
- Reconciliation

## Phase 6 – Operational readiness

- Dashboard and reporting
- Integration monitoring
- Automatic retries
- Error handling
- Audit logs
