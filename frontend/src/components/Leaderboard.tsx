import { useSession } from '../lib/session';
import type { Rank } from '../lib/types';
import { CardHead } from './CardHead';

export function Leaderboard({ ranks }: { ranks: Rank[] }) {
  const { user } = useSession();
  return (
    <section className="panel glass leaderboard" aria-labelledby="board-title">
      <CardHead icon="trophy" id="board-title" title="Leaderboard" note="Points from calling overs right" />
      {ranks.length === 0 ? (
        <p className="empty">Nobody has predicted yet. Call the next over and you go top.</p>
      ) : (
        <ol>
          {ranks.slice(0, 10).map((r) => (
            <li key={r.userId} className={r.userId === user?.id ? 'me' : ''}>
              <span className={`rank num place${r.rank}`}>{r.rank}</span>
              <span className="name">{r.name}{r.userId === user?.id && ' (you)'}<small>{r.correct} of {r.predictions} exactly right</small></span>
              <span className="points num"><b>{r.points}</b> pts</span>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
