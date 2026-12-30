import React, { useCallback, useEffect, useState } from 'react';
import { api } from '../api.js';

export default function Integrations() {
  const [notifications, setNotifications] = useState([]);
  const [hooks, setHooks] = useState([]);
  const [deliveries, setDeliveries] = useState([]);
  const [url, setUrl] = useState('');
  const [secret, setSecret] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    const [n, h, d] = await Promise.all([api.notifications(), api.webhooks(), api.deliveries()]);
    setNotifications(n.data);
    setHooks(h.data);
    setDeliveries(d.data);
  }, []);

  useEffect(() => {
    load().catch((e) => setError(e.message));
    const t = setInterval(() => load().catch(() => {}), 4000);   // events arrive asynchronously via the outbox
    return () => clearInterval(t);
  }, [load]);

  async function add(e) {
    e.preventDefault();
    setError('');
    try {
      const { data } = await api.createWebhook(url);
      setSecret(data);
      setUrl('');
      await load();
    } catch (err) {
      setError(err.message);
    }
  }

  const act = (fn) => async () => { try { await fn(); await load(); } catch (e) { setError(e.message); } };

  return (
    <div className="stack">
      {error && <p className="error" role="alert">{error}</p>}

      <section className="panel">
        <h2>Notifications</h2>
        {notifications.length === 0 ? (
          <p className="muted">Nothing yet. Notifications arrive a moment after a transfer completes.</p>
        ) : (
          <ul className="plain">
            {notifications.map((n) => (
              <li key={n.id}>{n.message} <span className="muted">{new Date(n.createdAt).toLocaleTimeString()}</span></li>
            ))}
          </ul>
        )}
      </section>

      <section className="panel">
        <h2>Webhooks</h2>
        <p className="muted">We POST a signed JSON event to your URL for every transfer you send or receive. Failed deliveries are retried with growing delays, then parked as “DEAD” until you redrive them.</p>
        <form onSubmit={add} className="inline">
          <input value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://example.com/ledgerpay-hook" required />
          <button className="primary">Add webhook</button>
        </form>
        {secret && (
          <p className="notice info">
            Signing secret for {secret.url} (shown once): <code>{secret.secret}</code>
          </p>
        )}
        <ul className="plain">
          {hooks.map((h) => (
            <li key={h.id}>{h.url} <button className="quiet" onClick={act(() => api.deleteWebhook(h.id))}>Remove</button></li>
          ))}
        </ul>
      </section>

      <section className="panel wide">
        <h2>Deliveries</h2>
        {deliveries.length === 0 ? (
          <p className="muted">No deliveries yet. Add a webhook, then make a transfer.</p>
        ) : (
          <table>
            <thead><tr><th>#</th><th>Event</th><th>Status</th><th className="num">Attempts</th><th>Last error</th><th></th></tr></thead>
            <tbody>
              {deliveries.map((d) => (
                <tr key={d.id}>
                  <td>{d.id}</td>
                  <td className="hash">{d.eventId.slice(0, 8)}</td>
                  <td><span className={`pill ${d.status.toLowerCase()}`}>{d.status}</span></td>
                  <td className="num">{d.attempts}</td>
                  <td>{d.lastError || ''}</td>
                  <td>{d.status === 'DEAD' && <button onClick={act(() => api.redrive(d.id))}>Redrive</button>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}
