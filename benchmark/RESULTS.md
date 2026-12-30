# Benchmark results (fill in with YOUR numbers)

Machine: <CPU / RAM> · MySQL 8.4 in Docker · pool size 30 · 50 VUs · 30 s per run.
Do not publish numbers you did not measure.

| Strategy    | Mode    | Throughput (req/s) | p95 (ms) | p99 (ms) | Retries (total) | Errors |
|-------------|---------|--------------------|----------|----------|-----------------|--------|
| pessimistic | uniform |                    |          |          |                 |        |
| optimistic  | uniform |                    |          |          |                 |        |
| atomic      | uniform |                    |          |          |                 |        |
| pessimistic | hot     |                    |          |          |                 |        |
| optimistic  | hot     |                    |          |          |                 |        |
| atomic      | hot     |                    |          |          |                 |        |

After every run: `curl -H "Authorization: Bearer <token>" localhost:8080/api/audit/verify` must say `"ok": true`.

## What to write down
- Which strategy wins uniform vs. hot, and why (lock hold time, retry storms).
- What happened to the optimistic strategy's retry counter in hot mode.
