# Learning path: study LedgerPay in 8 phases

Each phase: **read** the files, **understand** the concepts, **do** the exercise, then answer the **interview questions** out loud. Do them in order; later phases assume earlier ones.

---
## Phase 1: Schema and money
**Read:** `db/migration/V1__core_schema.sql`, `V3__seed_treasury.sql`, `account/Account.java`
**Concepts:** money as integer minor units (never float), CHECK constraints as a last line of defence, why Flyway owns the schema (`ddl-auto: none`), foreign keys, why a treasury account makes deposits double-entry.
**Do:** try `UPDATE accounts SET balance = -5 WHERE id = 2` in MySQL and read the error.
**Interview:** Why not `double` for money? What does the CHECK constraint protect against that application code can't?

## Phase 2: Auth and request pipeline
**Read:** `config/SecurityConfig`, `security/*`, `auth/*`, `common/GlobalExceptionHandler`
**Concepts:** stateless JWT (signature, expiry), filter chain order, BCrypt, why CSRF is disabled for bearer tokens, no user enumeration on login, problem+json errors.
**Do:** call `/api/accounts/me` with no token, a tampered token, and a valid one.
**Interview:** JWT in `sessionStorage` vs httpOnly cookie, what are the trade-offs? Why derive the sender from the token instead of the request body? (BOLA/IDOR)

## Phase 3: One transfer, one transaction
**Read:** `transfer/TransferExecutor`, `ledger/LedgerService`, `ledger/LedgerHasher` (ignore hashes for now)
**Concepts:** ACID, `@Transactional` boundaries and why proxies make self-calls ignore them, double-entry bookkeeping, why executor and orchestrator are separate beans.
**Do:** throw an exception after the debit in a scratch copy and confirm nothing persists.
**Interview:** What exactly rolls back if the ledger insert fails? Why is `LedgerService.append` `MANDATORY`?

## Phase 4: Concurrency (the core of the project)
**Read:** `transfer/strategy/*`, `AccountRepository`, `TransferService.isRetryable`, `AbstractTransferConcurrencyTest`
**Concepts:** lost update, double spend, isolation levels (READ COMMITTED vs MySQL's default REPEATABLE READ), row locks vs gap locks, `SELECT … FOR UPDATE`, deadlock and **ordered locking**, `@Version` optimistic locking, atomic conditional `UPDATE`, Hibernate persistence-context staleness (why `findCurrency` returns a scalar), retry with jittered backoff.
**Do:** remove the `min/max` ordering in `PessimisticStrategy`, run the random-transfer test, and watch deadlocks appear. Then restore it.
**Interview:** Why can opposing transfers deadlock and how does ordering fix it? When does optimistic beat pessimistic and when does it collapse? Why is READ COMMITTED chosen here?

## Phase 5: Idempotency
**Read:** `idempotency/*`, `TransferService.transfer`, `IdempotencyTest`, `frontend/src/util.js` (`useIntent`)
**Concepts:** at-least-once clients, idempotency keys, request fingerprints, claim-then-complete lifecycle, `INSERT IGNORE` vs catching duplicate-key exceptions, `REQUIRES_NEW`, why completion shares the transfer's transaction, releasing keys on failure, stale-key sweeping.
**Do:** `curl` the same transfer twice with one key, then once with a changed amount.
**Interview:** What if the server crashes after the transfer commits but before the response is sent? What if it crashes before commit? Why store the response?

## Phase 6: Tamper-evident ledger and audit
**Read:** `ledger/LedgerHasher`, `LedgerAuditService`, `V1` triggers, `LedgerAuditTest`
**Concepts:** append-only tables, hash chains (like a mini blockchain without consensus), invariants (Σ debits = Σ credits, Σ balances = 0), consistent-snapshot reads for audits, defence in depth.
**Do:** drop the trigger by hand, edit a row, call `/api/audit/verify`, read the violation.
**Interview:** What does the hash chain prove and what doesn't it prove? (Hint: someone who can rewrite the whole chain.) How would you anchor it externally?

## Phase 7: Outbox, notifications, webhooks
**Read:** `outbox/*`, `notification/*`, `webhook/*`, `OutboxAndWebhookTest`
**Concepts:** the dual-write problem, transactional outbox, `FOR UPDATE SKIP LOCKED` work queues, at-least-once delivery and idempotent consumers, claim-with-lease so no transaction spans a network call, exponential backoff with jitter, dead-letter queues, HMAC signatures with timestamps, SSRF.
**Do:** point a webhook at the dev sink with `?status=500`, watch attempts climb to DEAD, then redrive.
**Interview:** Why not just publish to Kafka inside the transfer method? What changes if you swap the relay for Kafka/Debezium? How does a receiver verify and dedupe your webhooks?

## Phase 8: Operability and delivery
**Read:** `application.yml`, `TransferService` (metrics), `benchmark/*`, `docker-compose.yml`, the Dockerfiles
**Concepts:** Micrometer timers and counters, Prometheus scraping, running benchmarks honestly (warm-up, same hardware, record contention metrics), Testcontainers vs in-memory DBs, multi-stage Docker builds, config via environment.
**Do:** run `benchmark/transfers.js` in `uniform` and `hot` mode for each strategy and fill `RESULTS.md`.
**Interview:** Explain your benchmark result. What would you change to scale beyond one MySQL primary?

---
### Capstone ideas once you own the code
1. Plug a rules engine (your RuleFlow project) in before `strategy.move` for velocity and amount limits.
2. Replace the polling outbox relay with Debezium → Kafka.
3. Anchor the latest ledger hash daily to an external system and verify it in the audit.
4. Add refresh tokens with rotation.
