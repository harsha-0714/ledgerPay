import React, { useCallback, useEffect, useState } from 'react';
import { api } from '../api.js';
import { fmt, isAmbiguousFailure, toMinor, useIntent } from '../util.js';

export default function Dashboard({ user }) {
  const [account, setAccount] = useState(null);
  const [transfers, setTransfers] = useState([]);
  const [notice, setNotice] = useState(null);
  const [last, setLast] = useState(null);   // last transfer request, kept so it can be replayed

  const refresh = useCallback(async () => {
    const [a, t] = await Promise.all([api.me(), api.transfers()]);
    setAccount(a.data);
    setTransfers(t.data);
  }, []);

  useEffect(() => {
    refresh().catch((e) => setNotice({ kind: 'error', text: e.message }));
  }, [refresh]);

  async function replay() {
    try {
      const { data, replayed } = await api.transfer(last.body, last.key);
      setNotice({
        kind: replayed ? 'info' : 'ok',
        text: replayed
          ? `Same Idempotency-Key, same answer: transfer #${data.id} was returned again and nothing was charged twice.`
          : `Transfer #${data.id} went through.`,
      });
      await refresh();
    } catch (e) {
      setNotice({ kind: 'error', text: e.message });
    }
  }

  return (
    <div className="grid">
      <section className="balance">
        <p className="label">Available balance</p>
        <p className="amount">{account ? fmt(account.balance) : '…'}</p>
        <p className="muted">Share Account No. <strong>{user.accountId}</strong> to receive money.</p>
      </section>

      {notice && <p className={`notice ${notice.kind}`} role="status">{notice.text}</p>}

      <DepositForm onDone={refresh} onNotice={setNotice} />
      <SendForm onDone={refresh} onNotice={setNotice} onSent={setLast} />

      {last && (
        <section className="panel">
          <h2>Retry safely</h2>
          <p className="muted">Send the last transfer again with the same Idempotency-Key. The server should answer with the original result and move no money.</p>
          <button onClick={replay}>Replay last transfer</button>
        </section>
      )}

      <section className="panel wide">
        <h2>Recent transfers</h2>
        {transfers.length === 0 ? (
          <p className="muted">No transfers yet. Add money above, then send some to another account.</p>
        ) : (
          <table>
            <thead><tr><th>#</th><th>From</th><th>To</th><th className="num">Amount</th><th>Note</th><th>When</th></tr></thead>
            <tbody>
              {transfers.map((t) => (
                <tr key={t.id}>
                  <td>{t.id}</td>
                  <td>{t.fromAccountId === 1 ? 'Treasury' : t.fromAccountId}</td>
                  <td>{t.toAccountId}</td>
                  <td className={`num ${t.toAccountId === user.accountId ? 'cr' : 'dr'}`}>
                    {t.toAccountId === user.accountId ? '+' : '−'}{fmt(t.amount)}
                  </td>
                  <td>{t.reference || ''}</td>
                  <td>{new Date(t.createdAt).toLocaleString()}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}

function DepositForm({ onDone, onNotice }) {
  const [amount, setAmount] = useState('');
  const [busy, setBusy] = useState(false);
  const intent = useIntent();

  async function submit(e) {
    e.preventDefault();
    const minor = toMinor(amount);
    if (!minor) return onNotice({ kind: 'error', text: 'Enter an amount like 250 or 250.50.' });
    setBusy(true);
    try {
      await api.deposit(minor, intent.get());
      intent.reset();
      setAmount('');
      onNotice({ kind: 'ok', text: `${fmt(minor)} added to your wallet.` });
      await onDone();
    } catch (err) {
      if (!isAmbiguousFailure(err)) intent.reset();
      onNotice({ kind: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h2>Add money</h2>
      <p className="muted">Demo top-up funded by the treasury account.</p>
      <label>Amount (INR)
        <input inputMode="decimal" value={amount} onChange={(e) => { intent.reset(); setAmount(e.target.value); }} placeholder="500" />
      </label>
      <button className="primary" disabled={busy}>Add money</button>
    </form>
  );
}

function SendForm({ onDone, onNotice, onSent }) {
  const [to, setTo] = useState('');
  const [amount, setAmount] = useState('');
  const [reference, setReference] = useState('');
  const [busy, setBusy] = useState(false);
  const intent = useIntent();
  const edit = (setter) => (e) => { intent.reset(); setter(e.target.value); };

  async function submit(e) {
    e.preventDefault();
    const minor = toMinor(amount);
    if (!minor || !/^\d+$/.test(to)) {
      return onNotice({ kind: 'error', text: 'Enter the recipient’s account number and an amount like 250 or 250.50.' });
    }
    const key = intent.get();
    const body = { toAccountId: Number(to), amount: minor, reference: reference || null };
    setBusy(true);
    try {
      const { data } = await api.transfer(body, key);
      onSent({ key, body });
      intent.reset();
      setAmount('');
      setReference('');
      onNotice({ kind: 'ok', text: `Sent ${fmt(data.amount)} to account ${data.toAccountId}.` });
      await onDone();
    } catch (err) {
      if (!isAmbiguousFailure(err)) intent.reset();
      onNotice({
        kind: 'error',
        text: isAmbiguousFailure(err) ? `${err.message} It is safe to press Send again: the same Idempotency-Key is reused.` : err.message,
      });
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="panel" onSubmit={submit}>
      <h2>Send money</h2>
      <label>Recipient account number
        <input inputMode="numeric" value={to} onChange={edit(setTo)} placeholder="2" />
      </label>
      <label>Amount (INR)
        <input inputMode="decimal" value={amount} onChange={edit(setAmount)} placeholder="100.00" />
      </label>
      <label>Note (optional)
        <input value={reference} onChange={edit(setReference)} maxLength={140} />
      </label>
      <button className="primary" disabled={busy}>Send</button>
    </form>
  );
}
