import React, { useEffect, useState } from 'react';
import { api } from '../api.js';
import { fmt, shortHash } from '../util.js';

export default function Ledger() {
  const [entries, setEntries] = useState([]);
  const [report, setReport] = useState(null);
  const [error, setError] = useState('');
  const [checking, setChecking] = useState(false);

  useEffect(() => {
    api.ledger().then((r) => setEntries(r.data)).catch((e) => setError(e.message));
  }, []);

  async function verify() {
    setChecking(true);
    setError('');
    try {
      setReport((await api.verify()).data);
    } catch (e) {
      setError(e.message);
    } finally {
      setChecking(false);
    }
  }

  return (
    <div className="stack">
      <section className="panel">
        <h2>Check the books</h2>
        <p className="muted">Recomputes every hash, every running balance and the debit/credit totals across the whole system.</p>
        <button className="primary" onClick={verify} disabled={checking}>{checking ? 'Checking…' : 'Verify ledger'}</button>
        {report && (
          <div className={`notice ${report.ok ? 'ok' : 'error'}`} role="status">
            {report.ok
              ? `Books balance. ${report.entriesChecked} entries across ${report.accountsChecked} accounts, every hash chain intact.`
              : (<><strong>Problems found:</strong><ul>{report.violations.map((v) => <li key={v}>{v}</li>)}</ul></>)}
          </div>
        )}
        {error && <p className="error" role="alert">{error}</p>}
      </section>

      <section className="panel wide">
        <h2>Your ledger</h2>
        {entries.length === 0 ? (
          <p className="muted">Nothing recorded yet. Entries appear here as soon as money moves.</p>
        ) : (
          <table className="ruled">
            <thead>
              <tr><th>Seq</th><th className="num">Debit</th><th className="num">Credit</th><th className="num">Balance</th><th>Transfer</th><th>Hash</th><th>Previous</th></tr>
            </thead>
            <tbody>
              {entries.map((e) => (
                <tr key={e.seq}>
                  <td>{e.seq}</td>
                  <td className="num dr">{e.direction === 'DEBIT' ? fmt(e.amount) : ''}</td>
                  <td className="num cr">{e.direction === 'CREDIT' ? fmt(e.amount) : ''}</td>
                  <td className="num">{fmt(e.balanceAfter)}</td>
                  <td>#{e.transferId}</td>
                  <td className="hash" title={e.hash}>{shortHash(e.hash)}</td>
                  <td className="hash" title={e.prevHash}>{shortHash(e.prevHash)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}
