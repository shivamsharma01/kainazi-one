# Seller operations product — features in plain language

**Audience:** business / ops readers (non-technical).  
**Purpose:** explain what a competing tool should do, based on the OMSGuru demo + public product, without jargon.  
**Related:** detailed evidence in `omsguru-capabilities.md`; broader roadmap notes in `omsguru_competitive_product_assessment.docx`.  
**Build docs for Phase 1:** Myntra MVP only — see `mvp-documentation-scope.md` and `architecture-modular-monolith.md` (modular monolith, not microservices yet).

---

## What this product is for

Marketplace sellers (especially on Myntra, and later Amazon / Flipkart / Meesho, etc.) need one place to:

1. See today’s orders and what is running late.  
2. Pack, label, and hand parcels to the courier without juggling five websites and Excel.  
3. Keep stock from overselling.  
4. Later: track returns and check whether the marketplace paid the right amount.

OMSGuru already sells this kind of “seller control room.” A competitor should **not** merely copy screens—it should make the same daily work **clearer, faster, and more automatic**.

---

## Part A — Features a seller will actually use every day (from the Myntra demo)

These were seen or clearly implied in the warehouse demo for a footwear seller on **Myntra**.

### 1. One order desk

- All Myntra orders in one list (with room later for other marketplaces).  
- Work queues such as: **needs stock / new / packed / ready to ship / cancelled / everything**.  
- Filters for simple vs combo vs multi-item orders, SKU, buyer state, and deadlines.  
- Live “time left” warnings so staff pack urgent orders first (often a same-day cut-off, e.g. ~2 pm in the demo).

### 2. Pulling orders in and keeping them up to date

- Buttons to **fetch** new orders and **sync** selected ones with the marketplace.  
- Clear status when sync last succeeded or failed (better than silent refresh).

### 3. Working in batches

- Select several orders and create a **batch** for the warehouse to process together.  
- See batch id and time on each order.

### 4. Myntra tag loops (plastic security tags)

Many Myntra items need a unique tag serial (often like `MP…`) before dispatch.

Today’s painful practice (from the demo): buy tags, maintain spreadsheets, paste serials, sometimes upload a bulk file that fails if numbers are not in sequence; otherwise enter one order at a time.

**Must-have in a better product**

- Flag orders that still need a tag.  
- Enter one starting serial and **auto-fill the next numbers** for the batch, with override per item.  
- Block or warn on duplicates / gaps; if serials are not sequential, allow **single-order** path instead of a broken bulk job.  
- Keep a simple history of who assigned which serial.

### 5. Pack → paperwork → dispatch

- Mark orders **packed** (system records invoice / courier / tracking when the marketplace provides them).  
- **Download invoices and shipping labels** in bulk (with a clear “working / done / failed” state).  
- **Dispatch**, then move to **ready to ship**.  
- Confirm shipment and manage **manifests** (the courier handover list)—including a reminder when manifests are still open.  
- Support courier handheld scan / handover so parcels are visible on the courier’s device after confirmation.

### 6. Order detail at a glance

On one order screen: channel ids, buyer region, SKU, COD amount if any, expected payout / tax hints, SLA, pack batch, and a place to enter the tag serial.

### 7. Basic stock guard

- Product list with stock, blocked/reserved, buffer, HSN, package size, combo flag.  
- Prefer not packing when the system thinks stock is zero.  
- Settings for how stock is shared across channels (even if only Myntra is live at first).

### 8. Light ops reporting

- Simple home numbers: new orders, ready to ship, problem orders, return issues (if data exists).  
- Export of pack activity for checking what was done.

### 9. Import helpers

- Ability to upload structured files for bulk updates (e.g. tag assignments), with clear success/failure—not a mysterious hang.

---

## Part B — Features OMSGuru advertises that were not fully shown in the demo

Treat these as **public product claims** (confirm with a live seller account). Useful for roadmap, not day-one MVP unless a pilot seller insists.

| Area | In plain language |
| --- | --- |
| Multi-channel sync | One stock number pushed to Amazon, Flipkart, Meesho, Ajio, Shopify, etc. |
| Returns hub | Know what should come back; scan, inspect good/bad; photos; claims; restock. Mobile app for floor staff. |
| Payment reconciliation | Check marketplace settlements vs expected fees; find problem invoices. |
| Accounting | Push sales/returns into Tally / Busy; GST summaries; profit & loss by product/channel/warehouse. |
| Warehouse purchasing | Purchase orders, goods receipt, gate pass, barcodes, transfers, FIFO / expiry. |
| Picklists & racks | Tell pickers which rack/bin; put-away; multi-warehouse. |
| 3PL / self-ship | Choose courier by pincode/weight/price; track COD collections. |
| Multi-user | Separate logins for warehouse vs finance vs owner. |
| Omnichannel extras | Offline / POS style orders; buy-online-pickup-in-store (claimed on listings). |

**Public pricing note:** OMSGuru’s own site says rates **as low as ₹0.75\* per order**; its Shopify listing says **₹2 per order**. Confirm real quotes with sales—do not treat either as final competitor pricing.

---

## Part C — How our product should feel easier

### Navigation (task-first, not “giant spreadsheet”)

Suggested top-level areas:

1. **Home** — what needs attention today (late SLA, open manifests, sync errors, missing tags).  
2. **Orders** — work queues + exceptions.  
3. **Inventory** — products, stock health, listing mapping.  
4. **Warehouse** — pick/pack/scan, handover (grow into this after MVP).  
5. **Returns** — later phase.  
6. **Money** — settlements & mismatches (later).  
7. **Channels** — connect Myntra now; add others without a new product.  
8. **Reports** — SLA misses, pack speed, returns rate (grow over time).  
9. **Settings** — company, warehouse, users, printers, rules.

### Design rules for warehouse staff

- Show **next action** and **what is blocking** it.  
- Prefer scanning over typing.  
- Bulk actions always preview: will succeed / skip / fail.  
- One timeline per order (sync → batch → tag → pack → label → dispatch → pickup).  
- One **exception inbox** instead of hunting across tabs.

---

## Part D — Automations that create real advantage

| Automation | Seller benefit | When |
| --- | --- | --- |
| Deadline-aware queue + alerts | Fewer missed Myntra cut-offs | MVP |
| Smart batch suggestions (SKU / SLA / courier) | Less manual selection | MVP |
| Tag-loop serial assistant | Kill the Excel step | MVP |
| Scan-to-pack check | Fewer wrong/short packs | MVP |
| Stock reserve + sync retry alerts | Less overselling | MVP |
| Document & open-manifest reminders | Cleaner courier handover | MVP |
| Return ageing / claim prep | Fewer lost returns | After MVP |
| Payout discrepancy detection | Find fee leakage | After MVP |
| Reorder suggestions | Fewer stockouts | Later |
| Simple rule builder (“if SLA &lt; 90 min, alert”) | Adapt without new code | Later |

**Safety:** auto-prepare and remind freely; keep human approval for cancel, risky stock edits, inconsistent dispatch, claims, and accounting posts. Every automation should leave a readable history.

---

## Part E — Suggested product phases (business view)

1. **Myntra pilot** — demo flows above, reliable enough for one real warehouse day.  
2. **Stronger stock + second channel** — multi-warehouse, buffers, one more marketplace.  
3. **Returns + money checks** — expected returns, inspection, settlement mismatches.  
4. **Scale** — more channels, roles, accounting export, mobile, purchasing/WMS depth.

**First win criterion:** a seller can connect Myntra, process new → tag → pack → label → dispatch → manifest **without Excel**, and see why something failed when it fails.

---

## Part F — What we are *not* copying

Use OMSGuru only as a **capability checklist**. Do not copy their screens, logos, document templates, or proprietary label layouts. Implement business needs independently (especially Myntra documents and tag rules—validate with official partner docs and the pilot seller).
