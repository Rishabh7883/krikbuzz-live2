import { describe, expect, it } from 'vitest';
import { applyBall, ballsUntilLock, mark, type MatchState } from './matchState';
import type { Ball, Match, Score } from './types';

const score = (over: Partial<Score> = {}) => ({ innings: 1, batting: 'MUM', bowling: 'CHE', runs: 0, wickets: 0, overs: '0.0', runRate: '0.00', inningsComplete: false, result: null, ...over }) as Score;
const ball = (seq: number, over: Partial<Ball> = {}) => ({
  type: 'ball', seq, game: 1, innings: 1, over: 1, ball: seq, runs: 1, runsBat: 1, extra: 'none', extraRuns: 0, wicket: null,
  score: score({ runs: seq, overs: `0.${seq}` }), extrasTotal: 0, fall: null, openOver: { game: 1, innings: 1, over: 2 },
  batters: [{ name: 'Sabnis', runs: seq, balls: seq, fours: 0, sixes: 0, howOut: 'not out', out: false }],
  bowling: { name: 'Tak', overs: `0.${seq}`, maidens: 0, runs: seq, wickets: 0, economy: '6.00' }, ...over,
}) as Ball;
const empty: MatchState = { match: { lastSeq: 0, game: 1, score: score() } as Match, cards: [], balls: [], summaries: [], chat: [], leaderboard: [] };

describe('applyBall', () => {
  it('updates one scorecard line in place', () => {
    const s = applyBall(applyBall(empty, ball(1))!, ball(2))!;
    expect(s.cards[0]!.batters).toHaveLength(1);
    expect(s.cards[0]!.batters[0]!.runs).toBe(2);
    expect(s.match.lastSeq).toBe(2);
  });
  it('ignores a repeat and reports a gap', () => {
    const s = applyBall(empty, ball(1))!;
    expect(applyBall(s, ball(1))).toBe(s);
    expect(applyBall(s, ball(3))).toBeNull();
  });
  it('starts a clean scorecard for a new game', () => {
    const s = applyBall(applyBall(empty, ball(1))!, ball(2, { game: 2 }))!;
    expect(s.cards).toHaveLength(1);
    expect(s.match.game).toBe(2);
  });
});

it('counts only legal balls towards the lock', () => {
  expect(ballsUntilLock([ball(1), ball(2, { extra: 'wide' }), ball(3)])).toBe(4);
});

it('marks balls the way a scorer does', () => {
  expect([mark(ball(1, { wicket: 'bowled' })), mark(ball(1, { extra: 'wide', extraRuns: 1 })), mark(ball(1, { runs: 0 })), mark(ball(1, { runs: 4 }))])
    .toEqual(['W', 'wd', '•', '4']);
});
