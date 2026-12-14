# Operations: production readiness

Operational guide for deploying, recovering, and monitoring Kainazi One as it exists in this repository today. Prefer this document over older deployment notes when they disagree.

Supported database: **MySQL 8.4** (Compose image `mysql:8.4`, Testcontainers integration tests, production Compose stack).

## Environment variable catalog

| Variable | Purpose | Secret? | Required in `prod` |
| --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Must include `prod` (never with `local`) | No | Yes |
| `SPRING_DATASOURCE_URL` | JDBC URL; must not disable SSL via `useSSL=false` | No (may embed host) | Yes |
| `SPRING_DATASOURCE_USERNAME` | DB user | Prefer treat as sensitive | Yes |
| `SPRING_DATASOURCE_PASSWORD` | DB password; known local defaults rejected | **Yes** | Yes |
| `KAINAZI_JWT_SECRET` | HMAC key for access JWTs (≥ 32 bytes); local placeholders rejected | **Yes** | Yes |
| `KAINAZI_SECRETS_KEY` | AES material for courier/marketplace credentials at rest (≥ 32 bytes) | **Yes** | Yes |
| `KAINAZI_SECRETS_KEY_ID` | Logical id embedded in versioned ciphertext (`v1:<id>:…`; default `k0`) | No | Recommended when rotating |
| `KAINAZI_SECRETS_PREVIOUS_KEY` | Previous encryption material during a rotation window only | **Yes** | Only during rotation |
| `KAINAZI_SECRETS_PREVIOUS_KEY_ID` | Id for previous key (default `prev`) | No | Only during rotation |
| `KAINAZI_SECRETS_REENCRYPT` | When `true`, re-encrypts stored credentials onto the active key at startup | No | Only during rotation |
| `KAINAZI_CORS_ALLOWED_ORIGINS` | Comma-separated exact browser origins; no `*`; https required | No | Yes |
| `KAINAZI_COOKIE_SECURE` | Refresh cookie Secure flag (`prod` forces `true`) | No | Forced true |
| `KAINAZI_SHIPPING_STORAGE` | Filesystem root for shipping labels **and** Tag Loop workbooks | No | Recommended (durable volume) |
| `SERVER_PORT` | HTTP listen port (default 8081) | No | No |
| `SERVER_SHUTDOWN` | `graceful` in prod Compose | No | Recommended |
| `SERVER_SHUTDOWN_TIMEOUT` | Drain window (default 30s) | No | No |
| `KAINAZI_LOGIN_MAX_FAILURES` / `KAINAZI_LOGIN_FAILURE_WINDOW` | Login throttle | No | No |
| `KAINAZI_MYNTRA_*` | Optional HTTP/rate-limit tuning only | No | No |
| `MYSQL_*` | Compose MySQL bootstrap only | Password fields **Yes** | For Compose |

Marketplace and courier **account** credentials are **not** environment variables. They are stored encrypted via the API using `KAINAZI_SECRETS_KEY`. Callback authentication uses the per-connection `x-api-key`, also encrypted at rest.

Startup never logs secret values. Failures name the property/env key only.

### Frontend production builds

The Angular app calls relative `/api/...` paths. Production builds do not embed backend secrets, JWT keys, DB passwords, or Myntra partner credentials. Serve the SPA behind a reverse proxy that forwards `/api` (and optionally `/actuator/health`) to the API.

### Local / test convenience

Profile `local` supplies development JWT/encryption defaults and enables MOCK marketplace. Profile `test` uses test secrets with `allow-development-defaults=true`. Neither profile may be combined with `prod` (`ProductionSafetyValidator` refuses `local`+`prod`).

## Fail-closed production checks

On `SPRING_PROFILES_ACTIVE=prod`:

1. `SecuritySecretsValidator` — JWT and encryption key present, ≥ 32 bytes, not known development defaults.
2. `ProductionSafetyValidator` — no development-default allowance, MOCK marketplace off, no local Myntra destinations, secure cookies, CORS present/non-wildcard/non-localhost/https, datasource URL/password present and not weak, JDBC URL must not set `useSSL=false`.

CORS with `allowCredentials=true` rejects `*` in `SecurityConfig` for every profile.

## Health, readiness, and shutdown

| Endpoint | Meaning |
| --- | --- |
| `GET /actuator/health/liveness` | Process is up (Kubernetes/Compose liveness) |
| `GET /actuator/health/readiness` | App can serve traffic; includes DB health |
| `GET /actuator/health` | Aggregate health (`show-details: never`) |

Only `health` is exposed over HTTP. Other actuator endpoints are not exposed.

Production and base config enable graceful shutdown (`server.shutdown=graceful` under `prod`) with a 30s lifecycle timeout so in-flight requests can finish before the JVM exits.

## Database migrations

- Flyway migrations live in `backend/src/main/resources/db/migration/` (`V1`…`V21` as of Assignment AC/AD).
- `spring.jpa.hibernate.ddl-auto=validate` — schema changes ship only as new Flyway scripts. **Do not edit applied migrations.**
- Fresh databases: start the API against empty MySQL 8.4; Flyway applies all versions.
- Existing databases: deploy a new API build; Flyway applies pending versions on startup. Failed migrations abort startup.
- Automated coverage: integration tests (Testcontainers MySQL 8.4), Assignment AC fresh-DB evidence through **V21**, and `FlywayMigrationFlowTest` (assert current head version in that test).

### Migration procedure

1. Take a verified backup (DB + file storage) before deploying a build that adds migrations.
2. Deploy a single API instance (or drain replicas) so only one Flyway runner applies the change if you later scale out.
3. Confirm `/actuator/health/readiness` returns 200.
4. Spot-check `flyway_schema_history` and a smoke path (login, open orders).
5. Keep the previous application image tagged for rollback. Schema roll-forward is preferred; do not invent down-migrations.

## Backup and restore

### What to back up

| Asset | Location today | Notes |
| --- | --- | --- |
| MySQL data | Compose volume / managed MySQL | Logical dumps via `scripts/backup-mysql.sh` |
| Shipping labels + Tag Loop workbooks | `KAINAZI_SHIPPING_STORAGE` (`LocalFileLabelStorage`) | Same directory tree; keys referenced from DB |
| Secrets | Host/secret manager | Not in git; rotate via redeploy with new env |

Local filesystem storage means labels and Tag Loop files are **host/volume local**. Redeploying without the volume loses blobs even if MySQL is intact. Multi-host active/active is not supported for this storage without shared filesystem or object storage (not implemented).

### Scripts

| Script | Role |
| --- | --- |
| `scripts/backup-mysql.sh` | `mysqldump` through Compose → `.sql.gz` (mode 600) |
| `scripts/backup-files.sh` | tar.gz of storage dir or Compose volume |
| `scripts/restore-mysql.sh` | Restore dump (requires `CONFIRM_RESTORE=YES`) |
| `scripts/verify-backup-restore.sh` | Disposable MySQL 8.4 backup→restore proof |

**Restore verification:** `./scripts/verify-backup-restore.sh` must pass in CI or before claiming backup readiness. A successful dump alone is not verification.

### Ordering for recovery

1. Stop writers (API).
2. Restore MySQL from the chosen dump into an empty or deliberately replaced schema.
3. Restore file storage archive into `KAINAZI_SHIPPING_STORAGE` so storage keys match DB rows.
4. Start API with `prod` secrets; wait for readiness.
5. Verify login, a shipment label download, and a Tag Loop workbook download if used.
6. Only then re-enable traffic.

### Retention, encryption, access

- Keep at least daily dumps for 7–30 days plus one weekly copy offline (operator policy).
- Store dumps with filesystem mode `600` and encrypt at rest (disk encryption or `gpg` before off-host sync). This repo does not ship cloud upload credentials.
- Restrict who can read backup directories and production env files.

## Credential encryption key rotation

Marketplace and courier credentials are encrypted with AES-GCM. Ciphertext format:

- **Current:** `v1:<keyId>:<base64(iv ‖ ciphertext+tag)>` — `v1` means AES-GCM as implemented today; `<keyId>` selects which configured key unwraps the blob
- **Legacy (pre-rotation):** unversioned `base64(iv ‖ ciphertext+tag)` — still readable with the active key, or with the previous key when configured

**Key material contract:** `KAINAZI_SECRETS_KEY` must be a high-entropy secret (≥ 32 UTF-8 bytes), not a short memorable passphrase. The runtime derives a 256-bit AES key via a single SHA-256 over that material (key extract, not a password KDF). Changing derivation or the `v1` ciphertext layout would require a new ciphertext version and a dual-read migration; do not change either casually.

Keys are never stored in the database and are never auto-removed. Key material comes only from environment / secret manager. Plaintext credentials are never logged, returned in APIs, or printed by the re-encryption job (counts and entity ids only). Re-encrypt runs only when `KAINAZI_SECRETS_REENCRYPT=true` (default false).

### Rotation procedure

1. **Back up** MySQL (and note the current `KAINAZI_SECRETS_KEY` / key id in the secret manager). Do not put key material in tickets or git.
2. **Configure dual keys** on a single API instance:
   - `KAINAZI_SECRETS_KEY` = **new** key material (≥ 32 bytes, high entropy)
   - `KAINAZI_SECRETS_KEY_ID` = new logical id (e.g. `k1`)
   - `KAINAZI_SECRETS_PREVIOUS_KEY` = **old** key material
   - `KAINAZI_SECRETS_PREVIOUS_KEY_ID` = old id (e.g. `k0`, matching legacy unwrap + old versioned rows)
3. **Deploy** with previous key present and `KAINAZI_SECRETS_REENCRYPT=false`. Smoke-test: open a channel/courier that needs credentials (or hit a path that decrypts) and confirm operations still work.
4. **Re-encrypt:** set `KAINAZI_SECRETS_REENCRYPT=true` and restart once. Startup runs an idempotent pass over `channel_connections` and `courier_configurations`. Check logs for `examined` / `updated` / `failed` / **`remaining`** counts only.
5. **Verify:** migration is complete only when **`failed=0` and `remaining=0`**. Do **not** treat `updated=0` alone as proof (a failed row can leave previous-key ciphertext in place). Spot-check marketplace/courier credential use. Re-run with the previous key still configured until `remaining=0`.
6. **Remove the previous key only after verification:** set `KAINAZI_SECRETS_REENCRYPT=false`, unset `KAINAZI_SECRETS_PREVIOUS_KEY` / id, redeploy. Keep the new key as `KAINAZI_SECRETS_KEY`.

### Interrupted rotation / rollback

- **Interrupted mid re-encrypt:** leave both keys configured and set `KAINAZI_SECRETS_REENCRYPT=true` again. Already-migrated rows are skipped; remaining legacy/old-key rows are retried.
- **Rollback to old app + old key only:** restore DB from the pre-rotation backup if any rows were re-encrypted under the new key and you must run an image that only knows the old key. Prefer forward-fix: keep previous key available until verification succeeds.
- **Wrong new key:** do not delete the previous key. Decrypt still uses key ids / legacy fallback while both keys are present.

## Deployment and rollback

### Local development (unchanged)

```bash
cp .env.example .env
docker compose up -d          # MySQL only
cd backend && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
cd frontend && npx ng serve
```

### Single-host production Compose

```bash
cp .env.production.example .env.production   # fill secrets
docker compose -f docker-compose.prod.yml --env-file .env.production up -d --build
```

- API: `127.0.0.1:8081`, web: `127.0.0.1:8080` (put TLS termination in front).
- Images: `backend/Dockerfile`, `frontend/Dockerfile`.
- Shipping/Tag Loop volume: `kainazi_shipping_labels`.

### Rollback

1. Keep the previous image digest/tag.
2. If the failed release **did not** apply a Flyway migration: redeploy the previous image; readiness should return.
3. If a migration **did** apply: restore DB (+ files) from the pre-deploy backup, then run the previous image. Do not edit old migration files to “undo”.

## Single-instance assumptions

Run **one API replica** unless you replace these in-memory controls:

| Mechanism | Class / area | Multi-replica risk |
| --- | --- | --- |
| Login failure throttle | `LoginAttemptGuard` | Counters not shared → weaker or uneven throttling |
| Myntra client rate limit | `MyntraRateLimiter` | Per-node limits; aggregate may exceed partner caps |
| Token refresh locks | `MyntraTokenManager` | Concurrent refreshes across nodes |
| MOCK seeded orders | `MockMarketplaceAdapter` | Dev/test only; disabled in prod |

DB leases and row locks (marketplace sync, Tag Loop jobs, inventory) are multi-instance safe. File storage is not shared across hosts without an external volume.

## Observability baseline

- Structured correlation via `X-Request-Id` (`RequestIdFilter`); echoed on API errors.
- Application logs: INFO root; avoid TRACE on security/crypto packages.
- Health probes for orchestrators; no heap/metrics endpoints exposed by default.
- Persist sync/booking failures in domain tables (`order_exceptions`, sync operations) for operational queues—not only logs.

## Related docs

- [ARCHITECTURE.md](../ARCHITECTURE.md) — domain and security design
- [README.md](../README.md) — local developer quick start
- [.env.production.example](../.env.production.example) — production env template
