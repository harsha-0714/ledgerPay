# LedgerPay

A digital wallet whose money movement stays correct under concurrency, retries and tampering.

**Spring Boot 3 · Java 17 · MySQL 8.4 · Flyway · JWT · React (Vite) · Docker · Testcontainers**

## What makes it more than CRUD

| Area | What it does | Where |
|---|---|---|
| Atomic transfers | One DB transaction: balances, transfer row, 2 ledger entries, outbox event, idempotency completion | `transfer/TransferExecutor` |
| Concurrency strategies | Pessimistic (ordered `FOR UPDATE`), optimistic (`@Version` + retry), atomic conditional `UPDATE`. Switch with `TRANSFER_STRATEGY` and benchmark | `transfer/strategy/*` |
| Idempotency | `Idempotency-Key` header, request fingerprint (reuse with different body → 422), in-progress → 409, stored response replay, failed requests release the key | `idempotency/*`, `transfer/TransferService` |
| Double-entry ledger | Every movement (deposits too, via a treasury account) is a debit + credit; sum of all balances is always 0 | `ledger/*`, migration V3 |
| Tamper-evident ledger | Append-only (DB triggers) + per-account SHA-256 hash chain + audit job/endpoint recomputing everything | `ledger/LedgerHasher`, `LedgerAuditService` |
| Transactional outbox | Events written in the same tx as the transfer, relayed with `SKIP LOCKED` | `outbox/*` |
| Notifications & webhooks | Idempotent consumer, HMAC-signed webhooks, retries with exponential backoff + jitter, dead-letter + redrive, SSRF guard | `webhook/*`, `notification/*` |
| Observability | Micrometer timers/counters, `/actuator/prometheus`, audit gauge | `TransferService`, `LedgerAuditService` |

## Run it

```bash
cp .env.example .env            # edit the secrets
docker compose up --build
# UI:  http://localhost:5173      API: http://localhost:8080
```

Local dev without Docker for the app: start MySQL (`docker compose up mysql`), then

```bash
cd backend && JWT_SECRET=$(openssl rand -base64 48) mvn spring-boot:run
cd frontend && npm install && npm run dev
```

Try it: register two users → "Add money" on one → send to the other's account number → open the **Ledger** tab and press **Verify ledger** → on the **Wallet** tab press **Replay last transfer** and watch nothing get charged twice.
To see webhooks (compose enables the built-in sink): add `http://backend:8080/api/dev/webhook-sink` as a webhook, transfer, then add `?status=500` to the URL to watch retries and the DEAD state.

## API

All amounts are integers in **minor units** (paise). `POST /api/transfers` and `/api/accounts/me/deposit` require `Idempotency-Key`.

| Method & path | Notes |
|---|---|
| `POST /api/auth/register`, `/api/auth/login` | returns JWT (15 min) |
| `GET /api/accounts/me` | balance |
| `POST /api/accounts/me/deposit` `{amount}` | demo top-up from treasury |
| `POST /api/transfers` `{toAccountId, amount, reference?}` | 201 new, 200 + `Idempotent-Replayed: true` on replay |
| `GET /api/transfers`, `GET /api/accounts/me/ledger` | paged history |
| `GET /api/audit/verify` | recompute hashes, balances, debit = credit |
| `GET/POST/DELETE /api/webhooks`, `GET /api/webhooks/deliveries`, `POST /api/webhooks/deliveries/{id}/redrive` | webhook management |
| `GET /api/notifications` | latest 50 |

Errors are RFC 7807 `application/problem+json` with a stable `code` (`INSUFFICIENT_FUNDS`, `IDEMPOTENCY_KEY_REUSED`, `REQUEST_IN_PROGRESS`, `TRANSFER_CONTENTION`, …).

## Tests

```bash
cd backend
mvn test                          # needs Docker (Testcontainers starts a real MySQL 8.4)
mvn test -Dgroups='!integration'  # unit tests only, no Docker
```

Integration tests run the same contract against all three strategies: 400 random concurrent transfers (including opposing A↔B pairs) conserve money and pass the audit; a hot account with 100 requests for 50 affordable payments yields exactly 50 successes. Idempotency tests cover duplicate, concurrent-duplicate, mismatched-payload and failed-then-retried keys. A tamper test proves the hash chain catches edits even after the trigger is dropped.

## Benchmark

`benchmark/transfers.js` (k6) + `benchmark/RESULTS.md` template. Run each strategy in `uniform` and `hot` mode and record your own numbers.

## Status of this code base

Written as a complete project, but **it has not been compiled or run by its author's tooling yet**: the build environment had no Maven Central or Docker access. The frontend builds; the Java sources parse cleanly. Expect to fix a few small compile or test issues on first run (`mvn test` is the first thing to do), and report anything odd.

## Known limitations (deliberate, worth knowing)

- The treasury row is a global hot spot for deposits (fine for a demo; real systems pre-fund or shard it).
- Outbox delivery is at-least-once and unordered; consumers dedupe by event id.
- JWT access tokens only (no refresh/revocation); token kept in `sessionStorage`.
- `/api/audit/verify` is open to any signed-in user; restrict it to an operator role in production.
- Webhook secrets are stored in plaintext (needed to sign); DNS rebinding is not fully closed (see `UrlValidator`).
- Single currency (INR); no KYC, limits or fraud rules (a natural place to plug in a rules engine before `strategy.move`).
