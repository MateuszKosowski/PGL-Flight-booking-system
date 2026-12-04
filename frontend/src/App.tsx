import { useCallback, useEffect, useRef, useState } from 'react';
import type { Notify } from './components/common';
import { FlightsPage } from './components/FlightsPage';
import { PassengersPage } from './components/PassengersPage';
import { ReservationsPage } from './components/ReservationsPage';

const tabs = [
  { id: 'reservations', label: 'Rezerwacje' },
  { id: 'flights', label: 'Loty' },
  { id: 'passengers', label: 'Pasażerowie' },
] as const;

type TabId = (typeof tabs)[number]['id'];

interface Toast {
  message: string;
  kind: 'success' | 'error';
}

export default function App() {
  const [tab, setTab] = useState<TabId>('reservations');
  const [toast, setToast] = useState<Toast | null>(null);
  const timer = useRef<number | undefined>(undefined);

  const notify: Notify = useCallback((message, kind = 'success') => {
    setToast({ message, kind });
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setToast(null), kind === 'error' ? 7000 : 4000);
  }, []);

  useEffect(() => () => window.clearTimeout(timer.current), []);

  return (
    <>
      <header className="topbar">
        <div className="topbar__inner">
          <div className="brand">
            <span className="brand__logo">✈</span>
            <div>
              <div className="brand__name">PGL</div>
              <div className="brand__sub">System rezerwacji lotów</div>
            </div>
          </div>
          <nav className="tabs">
            {tabs.map((t) => (
              <button
                key={t.id}
                className={`tab${tab === t.id ? ' tab--active' : ''}`}
                onClick={() => setTab(t.id)}
              >
                {t.label}
              </button>
            ))}
          </nav>
        </div>
      </header>

      <main className="container">
        {tab === 'reservations' && <ReservationsPage notify={notify} />}
        {tab === 'flights' && <FlightsPage notify={notify} />}
        {tab === 'passengers' && <PassengersPage notify={notify} />}
      </main>

      {toast && (
        <div className={`toast toast--${toast.kind}`} role="status" onClick={() => setToast(null)}>
          {toast.message}
        </div>
      )}
    </>
  );
}
