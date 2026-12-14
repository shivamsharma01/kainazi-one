# Stability Verification (Assignment AC)

> Automated stability evidence for **Kainazi One** at a fixed revision. This is not seller acceptance, not a full WCAG audit, and not production Myntra/courier proof.

**Verified revision:** `ad973a0` (`Harden frontend list reliability, forms, and order workspace UX.`)  
**Prior commits in scope:** `caca822` (Z), `642e866` (AA), `ad973a0` (AB)  
**Date:** 2026-12-14

---

## 1. Environment and versions

| Component | Version / value |
|---|---|
| Java | Temurin 21 (OpenJDK 21+35-LTS) |
| Spring Boot | 4.2.0 (`backend/pom.xml`) |
| Node | v22.23.2 |
| Angular | 22.3.x (`@angular/core` ^22.3.0, CLI ^22.3.1) |
| MySQL (Compose / Testcontainers / AC fresh) | **8.4.11** (`mysql:8.4`) |
| Flyway schema | **V21** (`V21__order_activity_idempotency.sql`) |
| Docker | 28.3.3 |
| OS host | Linux (local verification host) |

Local Compose MySQL (`docker-compose.yml`) remained available on `:3306`. AC fresh-DB checks used a disposable container `kainazi-mysql-ac-fresh` on **`:3307`** / database `kainazi_ac`.

---

## 2. Commands to reproduce

```bash
# Backend (requires Docker for Testcontainers)
cd backend && ./mvnw clean test package

# Frontend
cd frontend && npx ng test --watch=false
cd frontend && npx ng build --configuration=production

# Fresh MySQL 8.4 + Flyway V1–V21 (example used in AC)
docker run -d --name kainazi-mysql-ac-fresh \
  -e MYSQL_DATABASE=kainazi_ac -e MYSQL_USER=kainazi \
  -e MYSQL_PASSWORD=kainazi -e MYSQL_ROOT_PASSWORD=kainazi \
  -p 3307:3306 mysql:8.4
# wait until mysqladmin ping succeeds, then:
cd backend
SPRING_PROFILES_ACTIVE=local \
SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3307/kainazi_ac?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC' \
SPRING_DATASOURCE_USERNAME=kainazi SPRING_DATASOURCE_PASSWORD=kainazi \
SERVER_PORT=8081 \
java -jar target/kainazi-one-0.0.1-SNAPSHOT.jar

# Frontend smoke (proxy → :8081); use http://localhost:4200 (not 127.0.0.1) for CORS
cd frontend && npx ng serve --host 127.0.0.1 --port 4200
```

---

## 3. Backend test and package results

| Metric | Result |
|---|---|
| Command | `./mvnw clean test package` |
| Result | **BUILD SUCCESS** (~32 min) |
| Surefire suites | 80 XML reports |
| Tests | **309** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **0** |
| Artifact | `backend/target/kainazi-one-0.0.1-SNAPSHOT.jar` |

No flaky failures observed in this run. Transient MySQL “connection refused” lines appeared in logs during Testcontainers recycle between classes; they did not produce test failures.

---

## 4. Fresh database / Flyway

| Check | Result |
|---|---|
| Fresh empty schema | Applied **V1 → V21** successfully |
| Final version | **v21** (`order activity idempotency`) |
| Migration count | **21** successful rows in `flyway_schema_history` |
| V20 index present | `idx_inventory_reservations_tenant_ref_status` |
| V21 column present | `order_activity_events.idempotency_key` `varchar(160) NOT NULL` |
| Restart on migrated DB | Schema already at **21**; **no re-apply**; app started |
| Testcontainers confirmation | `FlywayMigrationFlowTest` passed (asserts version **21** + indexes) |

**V21 activity idempotency contract (authoritative):** Migration `V21__order_activity_idempotency.sql` **deletes all existing `order_activity_events` rows**, then adds `idempotency_key VARCHAR(160) NOT NULL` with a unique index per `(tenant_id, idempotency_key)`. There is **no** nullable/historical-row path. Callers may omit a dedupe key; `OrderActivityService` then allocates a unique `eventType:UUID` key so the NOT NULL constraint is always satisfied. Earlier AA draft wording that allowed `NULL` for historical rows was superseded before AA was committed (`642e866`).

MySQL server version on the fresh container: **8.4.11**.

---

## 5. Packaged application startup and API smoke

Against `kainazi_ac` on `:3307` with `SPRING_PROFILES_ACTIVE=local`:

| Check | Result |
|---|---|
| Packaged jar start | Started; liveness/readiness **UP** |
| `GET /actuator/health/liveness` | `200` `{"status":"UP"}` |
| `GET /actuator/health/readiness` | `200` `{"status":"UP"}` |
| `POST /api/auth/register` | `201` + access token (OWNER) |
| `POST /api/auth/login` | `200` + access token |
| `GET /api/me` (Bearer) | `200` OWNER / tenant |
| `POST /api/warehouses` | `201` persistence OK |
| `GET /api/products` | `200` empty page |
| Unauthenticated `GET /api/orders` | `401` ApiError + `requestId`; response/`X-Request-Id` present |
| Missing secrets (no `local` profile, empty JWT/secrets) | **Fail closed** — `IllegalStateException: kainazi.jwt.secret is required` |

---

## 6. Frontend test and production build

| Metric | Result |
|---|---|
| `npx ng test --watch=false` | **54** files, **234** tests passed |
| `npx ng build --configuration=production` | **Success** (initial ~298 kB raw) |

JSDOM/Vitest only — not a real-browser suite.

---

## 7. Primary workflow coverage (automated)

Existing FlowTests / integrity suites executed in the full backend run (all green). Mapping to AC workflow groups:

| Area | Representative suites (all passed) |
|---|---|
| A Identity / isolation | `IdentityFlowTest`, `AccountLifecycleFlowTest`, `RefreshTokenConcurrencyFlowTest`, `LoginThrottleFlowTest`, `TenantIsolationSecurityFlowTest`, `RoleAuthorizationFlowTest` |
| B Catalog / warehouse | `ProductFlowTest`, `WarehouseFlowTest`, `ChannelFlowTest`, `EligibilityLifecycleFlowTest` |
| C Inventory | `InventoryFlowTest`, `InventoryConcurrencyFlowTest` |
| D Orders | `OrderFlowTest`, `OrderLifecycleConcurrencyFlowTest`, `SellerWorkflowValidationTest` |
| E Fulfillment | `FulfillmentFlowTest`, `FulfillmentCancelFlowTest`, `FulfillmentLifecycleConcurrencyFlowTest`, `BatchPicklistCompletionFlowTest` |
| F Shipping | `ShippingFlowTest`, `ShippingReliabilityTest`, `CredentialReencryptionFlowTest` |
| G Marketplace | `MarketplaceFlowTest`, `MarketplaceReliabilityTest`, `MyntraMarketplaceFlowTest`, `MyntraCallbackInboundFlowTest` |
| H Returns / RTO | `ReturnFlowTest` (+ seller-day returns path) |
| I Tag Loop | `TagLoopFlowTest`, `TagLoopLifecycleIntegrityFlowTest`, `TagLoopAssignValidationFlowTest`, workbook/sequence unit tests |
| J Order ops | `OrderOpsFlowTest`, `OrderTimelineIntegrityFlowTest`, `SellerWorkflowValidationTest` work queues / exceptions path |
| Cross-cutting | `ErrorContractFlowTest`, `RequestIdMdcFlowTest`, `ProductionSafetyValidatorTest`, `ModuleBoundaryArchTest`, `FlywayMigrationFlowTest` |

`SellerWorkflowValidationTest`: **2** tests, **0** failures (seller-day + OWNER/MEMBER split). See `docs/seller-workflow-validation.md` for scenario limits (MOCK only; Tag Loop not in that script).

---

## 8. Security / tenant isolation

Covered by green suites above plus startup fail-closed check. Highlights verified by tests (not re-audited line-by-line in AC):

- Tenant-scoped access rejection (`TenantIsolationSecurityFlowTest`)
- OWNER vs MEMBER matrix (`RoleAuthorizationFlowTest` + seller-day member method)
- JWT/refresh rotation concurrency (`RefreshTokenConcurrencyFlowTest`)
- Credential cipher / re-encrypt (`CredentialCipherTest`, `CredentialReencryptionFlowTest`)
- Myntra URL safety / callback auth unit tests
- Production safety validator refuses unsafe prod defaults (`ProductionSafetyValidatorTest`)

No production secrets were introduced into reports.

---

## 9. Frontend/backend contract notes

- Register/login/`/api/me`/warehouse/product page shapes matched the Angular auth and warehouse/product clients during jar smoke.
- Browser login requires origin **`http://localhost:4200`** (default CORS). Using `http://127.0.0.1:4200` yields CORS failure / “Invalid email or password” UX — configuration constraint, not an auth bug.
- Component tests do **not** prove end-to-end UI↔API for every workflow; rely on FlowTests for business contracts.

---

## 10. Browser smoke (limited)

Environment: Cursor browser automation + `ng serve` + packaged jar on `:8081`.

| Check | Result |
|---|---|
| Login (`localhost:4200`) | Success → `/home` (AC Stability Co / OWNER) |
| Home work queues | Rendered |
| Orders | List/filters rendered |
| Inventory | Empty state “for these filters” + applied label |
| Returns | List/filters rendered |
| Exceptions | Queue filters rendered |
| Batches | Create vs filter panels; warehouse `AC Hub` selectable |
| Fulfillment / Shipping routes | HTTP 200 via SPA; visited in smoke navigation |
| Viewport | **390×844** mobile override exercised on operational screens |
| Desktop width | Default browser width also used during login/home/orders |

**Not performed:** screen-reader pass, full keyboard audit, tablet 768 systematic pass, WCAG claim.

---

## 11. Defects discovered in AC

| Severity | Finding | Disposition |
|---|---|---|
| Medium (ops note) | Browser origin `127.0.0.1:4200` fails CORS vs default `localhost:4200` allowlist | Documented; do not weaken CORS for AC |
| — | No critical/high product regressions found in full suites | — |

No application code changes were required to obtain green AC results.

---

## 12. Known blockers / non-blocking limitations

**Still blocking responsible production launch (unchanged):**

- No real-seller acceptance sign-off
- No production/sandbox Myntra partner proof; callbacks not treated as unverified business events by design
- No live courier provider
- Single-instance / local label storage / in-memory rate-limit assumptions (`docs/operations.md`)

**Non-blocking verification gaps preserved in the audit register:**

- A-20 / A-21 / A-35: no full real-device a11y/responsive claim from AC smoke alone
- P2-9 query-count evidence remains as previously recorded
- Frontend Vitest is JSDOM-only

---

## 13. Audit register

AC did **not** auto-promote `FIXED_NOT_FULLY_VERIFIED` findings. No status changes were required solely because suites passed. See `docs/audit-closure-register.md`.

---

## 14. Cleanup note

Disposable container `kainazi-mysql-ac-fresh` and local jar/`ng serve` processes may be stopped after verification (`docker rm -f kainazi-mysql-ac-fresh`).
