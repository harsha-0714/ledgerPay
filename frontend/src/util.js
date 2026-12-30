import { useRef } from 'react';

/** "125.50" -> 12550 (paise). Returns null for anything that is not a plain amount with <= 2 decimals. */
export function toMinor(input) {
  const s = String(input).trim();
  if (!/^\d+(\.\d{1,2})?$/.test(s)) return null;
  const [rupees, paise = ''] = s.split('.');
  const minor = Number(rupees) * 100 + Number(paise.padEnd(2, '0'));
  return minor > 0 ? minor : null;
}

export const fmt = (minor) =>
  (minor / 100).toLocaleString('en-IN', { style: 'currency', currency: 'INR' });

export const shortHash = (h) => (h ? `${h.slice(0, 8)}…${h.slice(-4)}` : '');

export const newKey = () =>
  crypto.randomUUID
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}-${Math.random().toString(16).slice(2)}`;

/**
 * One "intent" = one Idempotency-Key. The key is minted on the first submit and REUSED if the request
 * has to be repeated (timeout, 5xx, double-click). It is discarded when the user edits the form or the
 * server gave a definitive answer, so a genuinely new payment always gets a new key.
 */
export function useIntent() {
  const key = useRef(null);
  return {
    get: () => (key.current ??= newKey()),
    reset: () => { key.current = null; },
  };
}

/** Keep the key only when we cannot know whether the server processed the request. */
export const isAmbiguousFailure = (err) =>
  err.status === undefined || err.status >= 500 || err.status === 409;
