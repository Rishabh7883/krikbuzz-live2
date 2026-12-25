import type { Ball, BatterLine, ChatMessage, InningsCard, Match, MatchDetail, Rank, Summary } from './types';

export interface MatchState {
  match: Match;
  cards: InningsCard[];
  balls: Ball[];
  summaries: Summary[];
  chat: ChatMessage[];
  leaderboard: Rank[];
}

const KEEP_BALLS = 130;

export function fromServer(detail: MatchDetail, balls: Ball[], chat: ChatMessage[], leaderboard: Rank[]): MatchState {
  return {
    match: detail.match,
    cards: detail.scorecard,
    // The two requests are a moment apart: anything newer than the scorecard comes again over the socket.
    balls: balls.filter((b) => b.seq <= detail.match.lastSeq),
    summaries: detail.summaries,
    chat,
    leaderboard,
  };
}

/**
 * Applies one ball. Returns the same state for a ball already seen, and null when balls are missing in
 * between, which means the fan was away longer than the server keeps: the caller then loads afresh.
 */
export function applyBall(state: MatchState, ball: Ball): MatchState | null {
  const { match } = state;
  if (ball.seq <= match.lastSeq) return state;
  if (ball.seq > match.lastSeq + 1) return null;

  const cards = ball.game === match.game ? [...state.cards] : [];
  const at = ball.innings - 1;
  const card: InningsCard = cards[at] ?? {
    innings: ball.innings, batting: ball.score.batting, runs: 0, wickets: 0, overs: '0.0', runRate: '0.00',
    extras: 0, batters: [], bowlers: [], falls: [],
  };
  cards[at] = {
    ...card,
    runs: ball.score.runs, wickets: ball.score.wickets, overs: ball.score.overs, runRate: ball.score.runRate,
    extras: ball.extrasTotal,
    batters: ball.batters.reduce<BatterLine[]>(upsert, card.batters),
    bowlers: upsert(card.bowlers, ball.bowling),
    falls: ball.fall ? [...card.falls, ball.fall] : card.falls,
  };
  return {
    ...state,
    cards,
    balls: [...state.balls, ball].slice(-KEEP_BALLS),
    match: {
      ...match, lastSeq: ball.seq, game: ball.game, score: ball.score, openOver: ball.openOver,
      status: ball.score.result ? 'finished' : 'live',
    },
  };
}

function upsert<T extends { name: string }>(lines: T[], line: T): T[] {
  const i = lines.findIndex((l) => l.name === line.name);
  return i === -1 ? [...lines, line] : lines.with(i, line);
}

export function thisOver(balls: Ball[]): Ball[] {
  const last = balls.at(-1);
  if (!last) return [];
  return balls.filter((b) => b.game === last.game && b.innings === last.innings && b.over === last.over);
}

const isLegal = (b: Ball) => b.extra !== 'wide' && b.extra !== 'no_ball';

/** Legal balls left before the open over starts. */
export function ballsUntilLock(balls: Ball[]): number {
  const over = thisOver(balls);
  const last = over.at(-1);
  if (!last || last.score.inningsComplete) return 0;
  return 6 - over.filter(isLegal).length;
}

/** The short mark a scorer would write. */
export function mark(b: Ball): string {
  if (b.wicket) return 'W';
  if (b.extra === 'wide') return b.extraRuns > 1 ? `${b.extraRuns}wd` : 'wd';
  if (b.extra === 'no_ball') return b.runsBat ? `${b.runsBat}nb` : 'nb';
  if (b.extra === 'bye') return `${b.extraRuns}b`;
  if (b.extra === 'leg_bye') return `${b.extraRuns}lb`;
  return b.runs === 0 ? '•' : String(b.runs);
}

export type Tone = 'wicket' | 'six' | 'four' | 'dot' | 'plain';
export function tone(b: Ball): Tone {
  if (b.wicket) return 'wicket';
  if (b.runsBat === 6) return 'six';
  if (b.runsBat === 4) return 'four';
  return b.runs === 0 ? 'dot' : 'plain';
}

/** What a screen reader announces instead of the mark. */
export function spoken(b: Ball): string {
  if (b.wicket) return `Wicket, ${b.wicket.replace('_', ' ')}`;
  const extra = b.extra === 'none' ? '' : ` ${b.extra.replace('_', ' ')}`;
  return b.runs === 0 ? 'No run' : `${b.runs}${extra} run${b.runs === 1 ? '' : 's'}`;
}
