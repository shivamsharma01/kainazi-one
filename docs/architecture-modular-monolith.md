# Architecture decision: Modular Monolith (Phase 1)

**Status:** Agreed direction for the Myntra MVP and early multi-channel growth.  
**Stack assumption:** Spring Boot + Angular, single deployable backend until extraction is justified.

---

## Why not microservices for Phase 1

| Approach | Verdict for Myntra MVP |
| --- | --- |
| Classic “ball of mud” monolith | Easy now, painful later |
| **Modular monolith** | **Chosen** — one deploy, clear boundaries |
| Microservices from day one | Too much DevOps/network complexity for one channel |

Microservices can wait until a module needs independent scale, team ownership, or release cadence. Cursor can help extract later; carrying distributed systems early does not save time.

**Phase path:** Modular monolith (Myntra) → same shape (+ Amazon/Flipkart adapters) → warehouse/returns modules → **selective** service extraction only if needed.

---

## Architectural principles (give to Cursor)

### 1. Approach

- Build a **Modular Monolith** (Spring Boot + Angular).  
- **Do not** introduce microservices, service mesh, or multi-repo backends in Phase 1.  
- Separate business modules with clear responsibilities and one-way dependencies.

### 2. Future marketplaces (without building them now)

- Phase 1 supports **Myntra only**.  
- Marketplace-specific API auth, payloads, status maps, and errors live in **adapters**.  
- Common lifecycle (queue, batch, pack, documents, dispatch, stock gate) lives in **core modules**.  
- **Do not** implement Amazon/Flipkart/Meesho features or fake stubs that pretend full parity.

### 3. Canonical domain model

- Internal models: Order, OrderLine, Packet/Shipment, Inventory, FulfilmentDocument, AuditEvent.  
- Adapters map external payloads → canonical + **preserve** channel ids, raw payload, and channel-specific fields (e.g. Myntra packet/RTD).  
- Do not assume every marketplace shares identical fulfilment steps.

### 4. Module boundaries

Suggested packages (logical modules, **not** separate apps):

```
oms-platform/
  modules/
    order/           # lifecycle, queues, exceptions
    marketplace/
      core/          # ports/interfaces
      myntra/        # PPMP adapter only in Phase 1
    batch/
    fulfilment/      # pack, dispatch, manifest
    documents/       # invoice/label generation jobs
    inventory/       # basic stock gate
    automation/      # scheduled jobs, tag-serial assist
    identity/        # users/roles (minimal)
  infrastructure/    # DB, scheduler, security, outbox
  shared/
```

Rules:

- Each module owns its tables; no cross-module repository peeking.  
- Talk via application services, ports, or domain/application events.  
- No circular dependencies; don’t expose internal entities on APIs.  
- External HTTP to marketplaces **only** inside adapters.

### 5. Reliability (Phase 1, not optional)

- Idempotent sync/dispatch where marketplace retries happen.  
- Audit log for significant order actions.  
- Job retries with clear failure surfaces (exception inbox).  
- Transactional outbox if async events must not be lost.  
- Partial failure must not create duplicate orders or silent stock corruption.

### 6. Implementation discipline

- Prefer simple, maintainable code over premature frameworks.  
- Every abstraction must serve a **current** Myntra need or a **named** extensibility boundary (adapter port, canonical order).  
- Before large Cursor implementation: approve a **module responsibility list** and dependency sketch.

---

## Example port shape (illustrative)

```java
public interface MarketplaceIntegration {
    List<MarketplaceOrder> fetchNewOrders();
    void acknowledgeOrConfirm(String externalOrderId);
    ReadyToDispatchResult readyToDispatch(String externalLineOrPacketId);
    // Myntra-specific extras can live on a richer port or side interface
}
```

Myntra implements the port. Amazon later gets its own adapter—**not** a copy-paste of order business rules.

---

## Cursor instruction (short form)

> Build the Myntra MVP as a Spring Boot **modular monolith**. Isolate Myntra PPMP in `marketplace.myntra`. Keep a canonical order/fulfilment model in core modules. Do **not** add other marketplaces, microservices, or WMS/returns/finance modules unless asked. Keep boundaries clean so adapters can be added later without rewriting order lifecycle.

---

## Not in Phase 1 (architecture)

- Separate Integration / Warehouse / Reconciliation deployables  
- Kafka (unless a concrete MVP need appears)  
- Per-module databases  
- Building Amazon “just in case”
