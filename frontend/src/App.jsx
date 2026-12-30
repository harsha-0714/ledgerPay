import React, { useCallback, useEffect, useState } from 'react';
import { api, hasToken, setOnUnauthorized, setToken } from './api.js';
import Auth from './components/Auth.jsx';
import Dashboard from './components/Dashboard.jsx';
import Ledger from './components/Ledger.jsx';
import Integrations from './components/Integrations.jsx';

const TABS = [
  ['wallet', 'Wallet'],
  ['ledger', 'Ledger'],
  ['integrations', 'Notifications & webhooks'],
];

export default function App() {
  const [user, setUser] = useState(() => {
    try { return hasToken() ? JSON.parse(sessionStorage.getItem('lp_user')) : null; } catch { return null; }
  });
  const [tab, setTab] = useState('wallet');

  const logout = useCallback(() => {
    setToken(null);
    sessionStorage.removeItem('lp_user');
    setUser(null);
  }, []);

  useEffect(() => { setOnUnauthorized(logout); }, [logout]);

  const onAuth = ({ token, ...profile }) => {
    setToken(token);
    sessionStorage.setItem('lp_user', JSON.stringify(profile));
    setUser(profile);
  };

  if (!user) return <Auth onAuth={onAuth} api={api} />;

  return (
    <div className="shell">
      <header className="top">
        <div className="brand">LedgerPay</div>
        <nav aria-label="Sections">
          {TABS.map(([id, label]) => (
            <button key={id} className={tab === id ? 'tab on' : 'tab'} onClick={() => setTab(id)}>{label}</button>
          ))}
        </nav>
        <div className="who">
          <span>{user.fullName}</span>
          <span className="acct">Account No. {user.accountId}</span>
          <button className="quiet" onClick={logout}>Sign out</button>
        </div>
      </header>
      <main>
        {tab === 'wallet' && <Dashboard user={user} />}
        {tab === 'ledger' && <Ledger />}
        {tab === 'integrations' && <Integrations />}
      </main>
    </div>
  );
}
