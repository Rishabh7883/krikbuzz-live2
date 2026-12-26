import { ballsUntilLock, mark, spoken, thisOver, tone } from '../lib/matchState';
import type { Ball } from '../lib/types';

export function BallMark({ ball }: { ball: Ball }) {
  return <span className={`mark ${tone(ball)}`}><span aria-hidden="true">{mark(ball)}</span><span className="sr-only">{spoken(ball)}</span></span>;
}

export function OverStrip({ balls }: { balls: Ball[] }) {
  const over = thisOver(balls);
  const last = over.at(-1);
  if (!last) return null;
  const runs = last.score.overRuns.at(-1);
  return (
    <section className="over-strip glass" aria-label={`Over ${last.over}`}>
      <div className="over-name"><h2>Over {last.over}</h2><p>{last.bowler}</p></div>
      <ol>
        {over.map((b) => <li key={b.seq}><BallMark ball={b} /></li>)}
        {Array.from({ length: ballsUntilLock(balls) }, (_, i) => <li key={`left${i}`} aria-hidden="true"><span className="mark to-come" /></li>)}
      </ol>
      <p className="over-total num"><b>{runs}</b> {runs === 1 ? 'run' : 'runs'}</p>
    </section>
  );
}
