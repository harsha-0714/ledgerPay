// k6 load test for the transfer endpoint.
//   k6 run -e MODE=uniform benchmark/transfers.js     # many senders, random receivers (low contention)
//   k6 run -e MODE=hot     benchmark/transfers.js     # every VU sends from ONE account (worst-case contention)
// Restart the backend with TRANSFER_STRATEGY=pessimistic|optimistic|atomic between runs and record results
// in benchmark/RESULTS.md. Watch retries at /actuator/prometheus (ledgerpay_transfer_retries_total).
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080/api';
const USERS = Number(__ENV.USERS || 50);
const MODE = __ENV.MODE || 'uniform';
const RUN = Date.now();

export const options = {
  scenarios: {
    transfers: { executor: 'constant-vus', vus: Number(__ENV.VUS || 50), duration: __ENV.DURATION || '30s' },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
};

const json = (token, key) => ({
  headers: {
    'Content-Type': 'application/json',
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(key ? { 'Idempotency-Key': key } : {}),
  },
});

export function setup() {
  const users = [];
  for (let i = 0; i < USERS; i++) {
    const reg = http.post(`${BASE}/auth/register`, JSON.stringify({
      email: `bench-${RUN}-${i}@example.com`, password: 'benchmark-pass-1', fullName: `Bench ${i}`,
    }), json());
    if (reg.status !== 201) throw new Error(`register failed: ${reg.status} ${reg.body}`);
    const u = reg.json();
    // INR 10,00,000 per deposit, a few times, so the senders never run dry during the test
    for (let d = 0; d < 5; d++) {
      http.post(`${BASE}/accounts/me/deposit`, JSON.stringify({ amount: 100000000 }),
        json(u.token, `dep-${RUN}-${i}-${d}-${Math.random().toString(16).slice(2)}`));
    }
    users.push({ token: u.token, accountId: u.accountId });
  }
  return users;
}

export default function (users) {
  const sender = MODE === 'hot' ? users[0] : users[(__VU - 1) % users.length];
  let target = users[Math.floor(Math.random() * users.length)];
  if (target.accountId === sender.accountId) target = users[(users.indexOf(target) + 1) % users.length];

  const key = `k6-${RUN}-${__VU}-${__ITER}-${Math.random().toString(16).slice(2)}`;
  const res = http.post(`${BASE}/transfers`,
    JSON.stringify({ toAccountId: target.accountId, amount: 100, reference: 'bench' }), json(sender.token, key));
  check(res, { 'transfer accepted': (r) => r.status === 201 });
}
