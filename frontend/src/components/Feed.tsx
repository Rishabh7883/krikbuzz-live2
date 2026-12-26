import { useState } from 'react';
import { tone } from '../lib/matchState';
import type { Ball } from '../lib/types';
import { CardHead } from './CardHead';
import { BallMark } from './OverStrip';

const PAGE = 8;
const surname = (name: string) => name.split(' ').at(-1);
const legal = (b: Ball) => b.extra !== 'wide' && b.extra !== 'no_ball';

export function Feed({ balls }: { balls: Ball[] }) {
  const [filter, setFilter] = useState<'all' | 'big'>('all');
  const [shown, setShown] = useState(PAGE);
  const newestFirst = balls.toReversed().filter((b) => filter === 'all' || b.wicket || b.runsBat >= 4);
  const last = balls.at(-1);
  return (
    <section className="panel glass feed" aria-labelledby="feed-title">
      <CardHead icon="ball" id="feed-title" title="Ball by ball" note={last && `${surname(last.bowler)} to ${surname(last.striker)}`}>
        <div className="switch" role="group" aria-label="Filter the feed">
          <button aria-pressed={filter === 'all'} onClick={() => setFilter('all')}>All</button>
          <button aria-pressed={filter === 'big'} onClick={() => setFilter('big')}>Highlights</button>
        </div>
      </CardHead>
      {newestFirst.length === 0 && (
        <p className="empty">{balls.length ? 'No boundaries or wickets in the recent overs.' : 'The first ball will appear here.'}</p>
      )}
      <ol aria-label="Deliveries, newest first">
        {newestFirst.slice(0, shown).map((b) => (
          <li key={b.seq}>
            {filter === 'all' && (b.score.inningsComplete || (b.ball === 6 && legal(b))) && (
              <p className="over-end">
                <span>{b.score.inningsComplete ? 'End of innings' : `End of over ${b.over}`}</span>
                <span>{b.score.overRuns.at(-1)} runs</span>
                <span>{b.score.batting} {b.score.runs}/{b.score.wickets}</span>
              </p>
            )}
            <div className={`delivery ${tone(b)}`}>
              <span className="label num">{b.label}</span>
              <BallMark ball={b} />
              <div className="call">
                <p>{b.commentary}</p>
                <small>{surname(b.bowler)} to {surname(b.striker)}</small>
              </div>
              <span className="after num">{b.score.runs}/{b.score.wickets}</span>
            </div>
          </li>
        ))}
      </ol>
      {newestFirst.length > shown && <button className="button more" onClick={() => setShown(shown + PAGE)}>Show older balls</button>}
    </section>
  );
}
