export type Bucket = '0-5' | '6-10' | '11+';

export interface User { id: string; email: string; name: string; role: 'fan' | 'admin' }
export interface Team { code: string; name: string; players: { name: string }[] }
export interface OpenOver { game: number; innings: number; over: number }

export interface Score {
  innings: number; batting: string; bowling: string;
  runs: number; wickets: number; overs: string; runRate: string;
  target: number | null; runsNeeded: number | null; ballsLeft: number | null; requiredRate: string | null;
  striker: string; nonStriker: string; bowler: string | null; freeHit: boolean;
  overRuns: number[]; inningsComplete: boolean; result: string | null;
}

export interface BatterLine { name: string; runs: number; balls: number; fours: number; sixes: number; howOut: string; out: boolean }
export interface BowlerLine { name: string; overs: string; maidens: number; runs: number; wickets: number; economy: string }
export interface WicketFall { wicket: number; runs: number; batter: string; over: string }

export interface InningsCard {
  innings: number; batting: string; runs: number; wickets: number; overs: string; runRate: string; extras: number;
  batters: BatterLine[]; bowlers: BowlerLine[]; falls: WicketFall[];
}

export interface Match {
  id: string; title: string; venue: string; home: Team; away: Team; autoPlay: boolean;
  status: 'upcoming' | 'live' | 'finished';
  lastSeq: number; game: number; viewers: number; score: Score; openOver: OpenOver;
}

export interface Ball {
  type: 'ball'; seq: number; game: number; innings: number; over: number; ball: number; label: string;
  striker: string; bowler: string; runs: number; runsBat: number;
  extra: 'none' | 'wide' | 'no_ball' | 'bye' | 'leg_bye'; extraRuns: number;
  wicket: string | null; dismissed: string | null; zone: string; commentary: string; commentaryBy: 'ai' | 'house';
  score: Score; batters: BatterLine[]; bowling: BowlerLine; extrasTotal: number; fall: WicketFall | null; openOver: OpenOver;
}

export interface Summary { game: number; innings: number; headline: string; highlights: string[]; writtenBy: 'ai' | 'house' }
export interface ChatMessage { id: number; userId: string; name: string; text: string; createdAt: string }
export interface Rank { rank: number; userId: string; name: string; points: number; correct: number; predictions: number }
export interface Prediction {
  id: string; game: number; innings: number; over: number; bucket: Bucket;
  status: 'open' | 'scored' | 'void'; actualRuns: number | null; points: number;
}
export interface MatchDetail { match: Match; scorecard: InningsCard[]; summaries: Summary[] }

export type ServerMessage =
  | { type: 'hello'; firstSeq: number; lastSeq: number; viewers: number }
  | { type: 'pulse'; lastSeq: number; viewers: number }
  | Ball
  | { type: 'chat'; message: ChatMessage }
  | { type: 'over_result'; game: number; innings: number; over: number; runs: number; leaderboard: Rank[] }
  | { type: 'summary'; summary: Summary };
