import { useState } from 'react';
import type { BatterLine, InningsCard, Match, Summary } from '../lib/types';
import { CardHead } from './CardHead';

const strikeRate = (b: BatterLine) => (b.balls ? ((100 * b.runs) / b.balls).toFixed(0) : '-');

export function Scorecard({ match, cards, summaries }: { match: Match; cards: InningsCard[]; summaries: Summary[] }) {
  const [picked, setPicked] = useState<number | null>(null);
  const card = cards.find((c) => c.innings === picked) ?? cards.at(-1);
  if (!card) return null;
  const summary = summaries.find((s) => s.game === match.game && s.innings === card.innings);
  const team = match.home.code === card.batting ? match.home : match.away;
  const top = Math.max(...card.batters.map((b) => b.runs));
  const total = (key: 'fours' | 'sixes') => card.batters.reduce((sum, b) => sum + b[key], 0);
  const toBat = team.players.filter((p) => !card.batters.some((b) => b.name === p.name)).map((p) => p.name);

  return (
    <section className="panel glass scorecard" aria-labelledby="card-title">
      <CardHead icon="card" id="card-title" title="Scorecard" note={`${team.name} innings`}>
        {cards.length > 1 && (
          <div className="switch" role="group" aria-label="Innings">
            {cards.map((c) => (
              <button key={c.innings} aria-pressed={c === card} onClick={() => setPicked(c.innings)}>{c.batting}</button>
            ))}
          </div>
        )}
      </CardHead>
      <dl className="facts">
        <div><dt>Total</dt><dd>{card.runs}/{card.wickets}</dd></div>
        <div><dt>Overs</dt><dd>{card.overs}</dd></div>
        <div><dt>Run rate</dt><dd>{card.runRate}</dd></div>
        <div><dt>4s / 6s</dt><dd>{total('fours')} / {total('sixes')}</dd></div>
        <div><dt>Extras</dt><dd>{card.extras}</dd></div>
      </dl>
      <div className="tables">
        {summary && (
          <div className="summary">
            <h3>{summary.headline}</h3>
            <ul>{summary.highlights.map((h) => <li key={h}>{h}</li>)}</ul>
            {summary.writtenBy === 'ai' && <p className="muted small">Written by AI from the scorecard, with every number checked.</p>}
          </div>
        )}
        <table>
          <thead><tr><th scope="col">Batter</th><th scope="col"><abbr title="Runs">R</abbr></th><th scope="col"><abbr title="Balls">B</abbr></th><th scope="col"><abbr title="Fours">4s</abbr></th><th scope="col"><abbr title="Sixes">6s</abbr></th><th scope="col"><abbr title="Strike rate">SR</abbr></th></tr></thead>
          <tbody>
            {card.batters.map((b) => (
              <tr key={b.name} className={b.out ? '' : 'in'}>
                <th scope="row">{b.name}{top > 0 && b.runs === top && <span className="badge">Top score</span>}<small>{b.howOut}</small></th><td><b>{b.runs}</b></td><td>{b.balls}</td><td>{b.fours}</td><td>{b.sixes}</td><td>{strikeRate(b)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {toBat.length > 0 && <><h3>Yet to bat</h3><ul className="chips">{toBat.map((name) => <li key={name}>{name}</li>)}</ul></>}
        <table>
          <thead><tr><th scope="col">Bowler</th><th scope="col"><abbr title="Overs">O</abbr></th><th scope="col"><abbr title="Maidens">M</abbr></th><th scope="col"><abbr title="Runs">R</abbr></th><th scope="col"><abbr title="Wickets">W</abbr></th><th scope="col"><abbr title="Economy">Econ</abbr></th></tr></thead>
          <tbody>
            {card.bowlers.map((b) => (
              <tr key={b.name}><th scope="row">{b.name}</th><td>{b.overs}</td><td>{b.maidens}</td><td>{b.runs}</td><td><b>{b.wickets}</b></td><td>{b.economy}</td></tr>
            ))}
          </tbody>
        </table>
        {card.falls.length > 0 && (
          <><h3>Fall of wickets</h3><ul className="chips">{card.falls.map((f) => <li key={f.wicket}><b className="num">{f.runs}/{f.wicket}</b> {f.batter}, {f.over}</li>)}</ul></>
        )}
      </div>
    </section>
  );
}
