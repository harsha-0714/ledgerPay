// Thin fetch wrapper. The token lives in sessionStorage: it clears when the tab closes.
// (httpOnly cookies would be safer against XSS; the trade-off is discussed in docs/LEARNING_PATH.md.)
let token = sessionStorage.getItem('lp_token');
let onUnauthorized = () => {};

export const hasToken = () => Boolean(token);
export const setOnUnauthorized = (fn) => { onUnauthorized = fn; };
export function setToken(t) {
  token = t;
  if (t) sessionStorage.setItem('lp_token', t);
  else sessionStorage.removeItem('lp_token');
}

async function call(path, { method = 'GET', body, headers } = {}) {
  const res = await fetch('/api' + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { /* non-JSON error body */ }
  if (!res.ok) {
    if (res.status === 401 && token) onUnauthorized();
    const err = new Error(data?.detail || `Request failed (${res.status})`);
    err.status = res.status;
    err.code = data?.code;
    throw err;
  }
  return { data, replayed: res.headers.get('Idempotent-Replayed') === 'true' };
}

const idem = (key) => ({ 'Idempotency-Key': key });

export const api = {
  register: (b) => call('/auth/register', { method: 'POST', body: b }),
  login: (b) => call('/auth/login', { method: 'POST', body: b }),
  me: () => call('/accounts/me'),
  deposit: (amount, key) => call('/accounts/me/deposit', { method: 'POST', body: { amount }, headers: idem(key) }),
  transfer: (body, key) => call('/transfers', { method: 'POST', body, headers: idem(key) }),
  transfers: () => call('/transfers?size=15'),
  ledger: () => call('/accounts/me/ledger?size=25'),
  verify: () => call('/audit/verify'),
  notifications: () => call('/notifications'),
  webhooks: () => call('/webhooks'),
  createWebhook: (url) => call('/webhooks', { method: 'POST', body: { url } }),
  deleteWebhook: (id) => call(`/webhooks/${id}`, { method: 'DELETE' }),
  deliveries: () => call('/webhooks/deliveries'),
  redrive: (id) => call(`/webhooks/deliveries/${id}/redrive`, { method: 'POST' }),
};
