import { useState } from 'react';
import { messageOf } from '../lib/api';
import { useSession } from '../lib/session';

const ACTIONS: { label: string; body: object }[] = [
  { label: 'Bowl a ball', body: { balls: 1 } }, { label: 'Bowl six', body: { balls: 6 } },
  { label: 'Four', body: { outcome: '4' } }, { label: 'Six', body: { outcome: '6' } }, { label: 'Wicket', body: { outcome: 'W' } },
];

/** Hidden from fans for tidiness only. What stops them is the server, which answers 403. */
export function MatchControl({ matchId }: { matchId: string }) {
  const { user, authed } = useSession();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  if (user?.role !== 'admin') return null;

  const run = async (body: object) => {
    setBusy(true);
    setError('');
    try {
      await authed(`/api/matches/${matchId}/simulate`, body);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  };
  return (
    <section className="control glass" aria-label="Match control">
      <h2>Match control</h2>
      {ACTIONS.map((a) => <button key={a.label} className="button" disabled={busy} onClick={() => run(a.body)}>{a.label}</button>)}
      <span role="alert" className="error">{error}</span>
    </section>
  );
}
