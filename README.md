# Kainazi One

Seller operations application: Spring Boot modular monolith + Angular SPA + MySQL 8.4.

**Current milestone:** Formal stability gate **PASS_WITH_DOCUMENTED_LIMITATIONS** (Assignment AD) on application revision `ad973a0` (AC evidence). Decision: [docs/stability-gate-decision.md](docs/stability-gate-decision.md). Suites + Flyway **V21**: [docs/stability-verification.md](docs/stability-verification.md). **Seller acceptance and production Myntra/courier proof remain pending**. Finding statuses: [docs/audit-closure-register.md](docs/audit-closure-register.md).

## Docs

| Path | What |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Versions, packages, schema (Flyway **V1–V21**), auth, module APIs, known limits |
| [docs/stability-verification.md](docs/stability-verification.md) | Assignment AC reproducible stability evidence |
| [docs/stability-gate-decision.md](docs/stability-gate-decision.md) | Assignment AD formal stability gate decision |
| [docs/product-guide.md](docs/product-guide.md) | Product and workflow learning guide (Assignment AE) |
| [docs/status-and-scenario-handbook.md](docs/status-and-scenario-handbook.md) | Status machines, inventory effects, and scenario recovery (Assignment AF) |
| [docs/manual-test-plan.md](docs/manual-test-plan.md) | Manual test plan for Assignment AH (Assignment AG) |
| [docs/manual-test-data.md](docs/manual-test-data.md) | Synthetic dataset for manual testing (Assignment AG) |
| [docs/manual-test-execution-template.md](docs/manual-test-execution-template.md) | Manual run log and defect template (Assignment AG) |
| [docs/manual-test-results.md](docs/manual-test-results.md) | AH live execution status sheet |
| [docs/manual-test-defects.md](docs/manual-test-defects.md) | AH defect log |
| [docs/manual-test-evidence-index.md](docs/manual-test-evidence-index.md) | AH evidence index |
| [docs/authorization-matrix.md](docs/authorization-matrix.md) | OWNER vs MEMBER endpoint matrix |
| [docs/roadmap.md](docs/roadmap.md) | Delivery phases and current milestone |
| [docs/operations.md](docs/operations.md) | Production env catalog, health probes, backups, deploy/rollback, single-instance limits |
| [docs/integrations/myntra-ppmp-v4.md](docs/integrations/myntra-ppmp-v4.md) | Myntra PPMP V4 + Tag Loops contract coverage and gaps |
| [docs/modules/order-operations.md](docs/modules/order-operations.md) | Order ops lifecycle, batches, bulk actions, exceptions |
| [docs/accessibility.md](docs/accessibility.md) | Keyboard, drawer focus, responsive tables |
| [docs/audit-closure-register.md](docs/audit-closure-register.md) | Opus / Fable / Astra finding statuses |
| [docs/seller-workflow-validation.md](docs/seller-workflow-validation.md) | Automated seller-day scenario + blank real-seller checklist |

Original audits (unchanged): [engineering](docs/kainazi-one-engineering-audit.md), [QA](docs/kainazi-one-qa-audit.md), [UX](docs/kainazi-one-ux-audit.md).

## Prerequisites

- JDK 21 (`JAVA_HOME` must point at 21; Maven on 17 will fail)
- Maven 3.9+ (wrapper included under `backend/`)
- Node.js 22.22.3+ and npm
- Docker with Compose (MySQL 8.4 locally and for Testcontainers)

## Local setup

```bash
cp .env.example .env          # local values only; do not commit
docker compose up -d          # MySQL 8.4 on :3306 (db/user/password default kainazi)
```

**Backend** (`http://localhost:8081`):

```bash
cd backend
export JAVA_HOME=/path/to/jdk-21
set -a && source ../.env && set +a   # needs SPRING_PROFILES_ACTIVE=local
./mvnw spring-boot:run
```

**Frontend** (`http://localhost:4200`, proxies `/api` → 8081):

```bash
cd frontend
npm ci
npx ng serve
```

Register an OWNER at `/register`, then create MEMBER teammates while signed in as OWNER. There are no seeded seller accounts. Password rule: 8–72 UTF-8 bytes (see authorization and identity docs).

Liveness/readiness: `/actuator/health/liveness`, `/actuator/health/readiness`. Outside `local`, set unique `KAINAZI_JWT_SECRET` and `KAINAZI_SECRETS_KEY` (≥32 bytes). Full catalog: [docs/operations.md](docs/operations.md).

## Tests

```bash
cd backend && ./mvnw test          # unit + Testcontainers MySQL through Flyway V21
cd frontend && npm test            # Vitest via Angular CLI (JSDOM; not a real browser)
```

Docker must be running for backend integration tests.

## Production Compose (optional)

```bash
cp .env.production.example .env.production   # edit secrets
docker compose -f docker-compose.prod.yml --env-file .env.production up -d --build
```

Backup/restore: [docs/operations.md](docs/operations.md). MOCK marketplace and known dev secrets are refused under `prod`.
