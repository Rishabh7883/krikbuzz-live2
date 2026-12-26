import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { Ask } from './components/Ask';
import { Chat } from './components/Chat';
import { Feed } from './components/Feed';
import { Field } from './components/Field';
import { Leaderboard } from './components/Leaderboard';
import { LinkStatus } from './components/LinkStatus';
import { MatchControl } from './components/MatchControl';
import { OverStrip } from './components/OverStrip';
import { Predict } from './components/Predict';
import { RunsGraph } from './components/RunsGraph';
import { Scoreboard } from './components/Scoreboard';
import { Scorecard } from './components/Scorecard';
import { teamColour } from './lib/teams';
import { useMatch } from './lib/useMatch';

const TABS = [
  ['live', 'Live'], ['card', 'Scorecard'], ['predict', 'Predict'], ['chat', 'Chat'], ['ask', 'Ask'],
] as const;

export function MatchPage() {
  const { id = 'demo' } = useParams();
  const { state, link, error, notFound, viewers, caughtUp, overResult, clearCaughtUp, dropConnection } = useMatch(id);
  const [tab, setTab] = useState<(typeof TABS)[number][0]>('live');
  const [slow, setSlow] = useState(false);

  useEffect(() => {
    const timer = setTimeout(() => setSlow(true), 4_000);
    return () => clearTimeout(timer);
  }, []);
  const title = state && state.balls.length ? `${state.match.score.batting} ${state.match.score.runs}/${state.match.score.wickets}` : null;
  useEffect(() => {
    document.title = title ? `${title} | Krikbuzz Live` : 'Krikbuzz Live';
    return () => { document.title = 'Krikbuzz Live'; };
  }, [title]);

  const batting = state?.match.score.batting;
  useEffect(() => {
    if (batting) document.documentElement.style.setProperty('--team', teamColour(batting));
    return () => { document.documentElement.style.removeProperty('--team'); };
  }, [batting]);

  if (notFound) {
    return <main className="list"><div className="notice glass"><h1>There is no match here.</h1><Link to="/" className="button primary">See all matches</Link></div></main>;
  }
  if (!state) {
    return (
      <main className="match">
        <div className="hero"><Field balls={[]} />
          <div className="scoreboard glass skeleton" role="status">
            <p>{error ?? (slow ? 'The server is waking up. This can take a minute.' : 'Loading the match…')}</p>
          </div>
        </div>
      </main>
    );
  }

  const { match, balls, cards } = state;
  const online = link === 'live';
  const last = balls.at(-1);
  return (
    <main className="match" data-tab={tab}>
      <LinkStatus {...{ link, viewers, caughtUp, clearCaughtUp, dropConnection }} />
      {link === 'offline' && <p className="offline-note">Showing the last score you received. Missed balls will fill in when you are back.</p>}
      <div className="hero">
        <Field balls={balls} batting={match.score.batting} bowling={match.score.bowling} />
        {match.status === 'upcoming' ? (
          <section className="scoreboard glass"><h1>{match.title}</h1><p>No ball has been bowled yet. An admin starts this match.</p></section>
        ) : (
          <Scoreboard match={match} cards={cards} />
        )}
        <OverStrip balls={balls} />
        {match.status !== 'upcoming' && <RunsGraph score={match.score} card={cards[match.score.innings - 1]} />}
        <Predict state={state} overResult={overResult} online={online} />
      </div>
      {/* One polite announcement per over, not per ball: a ball every 2.5 seconds would never stop talking. */}
      <p className="sr-only" aria-live="polite">
        {overResult && last && `End of over ${overResult.over}: ${last.score.batting} ${last.score.runs} for ${last.score.wickets}`}
      </p>
      <MatchControl matchId={match.id} />
      <div className="panels">
        <div className="col-live"><Feed balls={balls} /></div>
        <div className="col-card"><Scorecard match={match} cards={cards} summaries={state.summaries} /></div>
        <div className="col-side">
          <Ask matchId={match.id} online={online} />
          <Chat matchId={match.id} messages={state.chat} online={online} />
          <Leaderboard ranks={state.leaderboard} />
        </div>
      </div>
      <nav className="tabs glass" aria-label="Match sections">
        {TABS.map(([key, name]) => (
          <button key={key} aria-current={tab === key ? 'true' : undefined} onClick={() => { setTab(key); scrollTo({ top: 0 }); }}>{name}</button>
        ))}
      </nav>
    </main>
  );
}
