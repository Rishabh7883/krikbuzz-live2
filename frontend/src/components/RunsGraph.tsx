import type { InningsCard, Score } from '../lib/types';
import { CardHead } from './CardHead';

/** "8.5" fell in over 9; "9.0" fell with the last ball of over 9. */
function overOf(overs: string) {
  const [done = 0, balls = 0] = overs.split('.').map(Number);
  return balls ? done + 1 : done;
}

/** Runs from each over as columns, with a marker for every wicket. */
export function RunsGraph({ score, card }: { score: Score; card?: InningsCard }) {
  const overs = score.overRuns.map((runs, i) => ({
    over: i + 1, runs, wickets: card?.falls.filter((f) => overOf(f.over) === i + 1).length ?? 0,
  }));
  if (!overs.length) return null;
  const best = overs.reduce((a, b) => (b.runs > a.runs ? b : a));
  const top = Math.max(12, best.runs);
  const say = (o: (typeof overs)[number]) => `Over ${o.over}: ${o.runs} run${o.runs === 1 ? '' : 's'}${o.wickets ? `, ${o.wickets} wicket${o.wickets === 1 ? '' : 's'}` : ''}`;

  return (
    <section className="graph glass" aria-labelledby="graph-title">
      <CardHead icon="bars" id="graph-title" title="Runs per over" note={best.runs > 0 ? `Best: ${best.runs} in over ${best.over}` : 'No runs yet'} />
      <ol className="columns-plot">
        {Array.from({ length: 20 }, (_, i) => overs[i]).map((o, i) => (
          <li key={i} className={o === overs.at(-1) && o ? 'now' : ''} tabIndex={o ? 0 : undefined} aria-hidden={o ? undefined : true}>
            {o && <>
              <span className="sr-only">{say(o)}</span>
              <span className="tip" aria-hidden="true">{say(o)}</span>
              <span className="fallen" aria-hidden="true">{Array.from({ length: o.wickets }, (_, w) => <i key={w} />)}</span>
              <span className="column" style={{ height: `${(o.runs / top) * 100}%` }} aria-hidden="true">{o === best && o.runs > 0 && <b>{o.runs}</b>}</span>
            </>}
          </li>
        ))}
      </ol>
      <div className="plot-foot" aria-hidden="true"><span>Over 1</span><span className="key"><i /> Wicket</span><span>20</span></div>
    </section>
  );
}
