import type { InningsCard, Match, Score } from '../lib/types';

/** Digits on tiles, like a scoreboard with numbers hung by hand. Only a digit that changes drops in. */
function Tiles({ value }: { value: string }) {
  return (
    <span className="tiles" aria-hidden="true">
      {[...value].map((c, i) => (
        <span key={i} className={c === '/' ? 'slash' : 'tile'}><span key={c}>{c}</span></span>
      ))}
    </span>
  );
}

function situation(s: Score) {
  if (s.result) return s.result;
  if (s.inningsComplete) return `End of the innings. Target ${s.runs + 1}`;
  if (s.target !== null) return `Need ${s.runsNeeded} from ${s.ballsLeft} balls`;
  return `${s.batting} batting first`;
}

export function Scoreboard({ match, cards }: { match: Match; cards: InningsCard[] }) {
  const s = match.score;
  const team = match.home.code === s.batting ? match.home : match.away;
  const first = s.innings === 2 ? cards[0] : undefined;
  const card = cards[s.innings - 1];
  const bowler = card?.bowlers.find((b) => b.name === s.bowler);

  return (
    <section className="scoreboard glass" aria-label="Scoreboard">
      <div className="score-top">
        <span className="team-badge" aria-hidden="true">{team.code}</span>
        <h1>{team.name}</h1>
        {first && <p className="muted small">{first.batting} {first.runs}/{first.wickets} ({first.overs})</p>}
      </div>
      <p className="score">
        <span className="sr-only">{s.runs} for {s.wickets} after {s.overs} overs</span>
        <Tiles value={`${s.runs}/${s.wickets}`} />
        <span className="overs" aria-hidden="true">{s.overs}<small>overs</small></span>
      </p>
      <p className="situation">{situation(s)}{s.freeHit && !s.inningsComplete && <span className="free-hit">Free hit</span>}</p>
      <dl className="rates">
        <div><dt>Run rate</dt><dd>{s.runRate}</dd></div>
        {s.requiredRate && <div><dt>Required</dt><dd>{s.requiredRate}</dd></div>}
        {s.target !== null && <div><dt>Target</dt><dd>{s.target}</dd></div>}
      </dl>
      {!s.inningsComplete && (
        <ul className="middle">
          <li className="columns" aria-hidden="true"><span>Batting</span><span>R</span><span>B</span><span>4s</span><span>6s</span></li>
          {[s.striker, s.nonStriker].map((name) => {
            const b = card?.batters.find((x) => x.name === name);
            return (
              <li key={name} className={name === s.striker ? 'striker' : ''}>
                <span>{name}{name === s.striker && <span className="on-strike" title="On strike"><span className="sr-only"> (on strike)</span></span>}</span>
                {([['runs', b?.runs], ['balls', b?.balls], ['fours', b?.fours], ['sixes', b?.sixes]] as const).map(([what, n]) => (
                  <span key={what} className="num">{n ?? 0}<span className="sr-only"> {what}</span></span>
                ))}
              </li>
            );
          })}
          {bowler && <li className="bowling"><span><small>Bowling</small>{bowler.name}</span><span className="num"><b>{bowler.wickets}/{bowler.runs}</b> in {bowler.overs}</span></li>}
        </ul>
      )}
    </section>
  );
}
