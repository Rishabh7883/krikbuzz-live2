import { memo, useMemo, type CSSProperties } from 'react';
import { spoken, tone, type Tone } from '../lib/matchState';
import { teamColour } from '../lib/teams';
import type { Ball } from '../lib/types';
import { Stadium } from './Stadium';

// The ground from above, tilted. The striker stands at the top end and faces down the pitch, so for a
// right-hander the off side is on the left of the screen.
export const CX = 600, CY = 300, RX = 560, RY = 262;
const BAT = { x: 600, y: 246 };
const RELEASE = { x: 600, y: 350 };

/** Where each region meets the rope (degrees, clockwise from the right) and how deep its fielder stands. */
const REGIONS: Record<string, { angle: number; depth: number }> = {
  'square leg': { angle: -8, depth: 0.62 }, midwicket: { angle: 36, depth: 0.6 }, 'long-on': { angle: 68, depth: 0.88 },
  'long-off': { angle: 112, depth: 0.88 }, cover: { angle: 146, depth: 0.6 }, point: { angle: 186, depth: 0.58 },
  third: { angle: 232, depth: 0.82 }, 'fine leg': { angle: 308, depth: 0.82 },
};
const REACH: Record<number, number> = { 0: 0.3, 1: 0.55, 2: 0.7, 3: 0.86 };

interface Point { x: number; y: number }

function towardsRope(angle: number, reach: number): Point {
  const a = (angle * Math.PI) / 180;
  const rope = { x: CX + RX * Math.cos(a), y: CY + RY * Math.sin(a) };
  return { x: BAT.x + (rope.x - BAT.x) * reach, y: BAT.y + (rope.y - BAT.y) * reach };
}

/** Spreads shots to the same region a little, always the same way for the same ball. */
const jitter = (seq: number) => ((seq * 7919) % 17) - 8;

function shot(b: Ball) {
  const noShot = b.extra !== 'none' || (b.wicket !== null && b.wicket !== 'caught' && b.wicket !== 'run_out');
  if (noShot) return null;
  const reach = b.runsBat >= 4 ? (b.runsBat === 6 ? 1.1 : 1) : b.wicket ? 0.72 : REACH[b.runsBat] ?? 0.3;
  const end = towardsRope((REGIONS[b.zone]?.angle ?? 90) + jitter(b.seq), reach);
  // A six travels in an arc: lift the middle of the curve. Everything else runs along the ground.
  const lift = b.runsBat === 6 ? 150 : b.wicket === 'caught' ? 90 : 0;
  const curve = `Q${(BAT.x + end.x) / 2} ${(BAT.y + end.y) / 2 - lift} ${end.x.toFixed(1)} ${end.y.toFixed(1)}`;
  return { end, curve, length: Math.hypot(end.x - BAT.x, end.y - BAT.y) };
}

const PAINT: Partial<Record<Tone, string>> = { four: 'FOUR', six: 'SIX', wicket: 'WICKET' };

interface PlayerProps { at: Point; colour: string; name: string; move?: Point; className?: string; bat?: boolean }

/** The outer group is where they stand, the inner one is where they run to, so CSS can animate the run. */
function Player({ at, colour, name, move, className = '', bat }: PlayerProps) {
  return (
    <g transform={`translate(${at.x} ${at.y})`}>
      <g className={`player ${className}`} style={{ transform: move ? `translate(${move.x}px, ${move.y}px)` : undefined }}>
        <circle cy="-12" r="26" fill="transparent" />
        {/* Two floodlights, so two shadows. */}
        <path d="M0 0 26 9M0 0-26 9" stroke="#0b3d1f" strokeWidth="7" strokeLinecap="round" opacity=".45" />
        <ellipse cy="1" rx="11" ry="4" fill="#0f4a27" />
        <g className="figure">
          <path d="M-3.5 0V-9M3.5 0V-9" stroke="#fff" strokeWidth="4" strokeLinecap="round" />
          <path d="M-7-9L-5.5-21h11L7-9z" fill={colour} stroke="#1b181c" strokeWidth="1.2" />
          <path d="M1.5-9V-21h4L7-9z" fill="#000" opacity=".25" />
          <circle cy="-26" r="5" fill="#b9784c" />
          <path d="M-5.5-27a5.5 5.5 0 0 1 11 0z" fill={colour} stroke="#1b181c" strokeWidth="1" />
          {bat && <path className="bat" d="M8-16 14-1" stroke="#f3d79b" strokeWidth="4.5" strokeLinecap="round" />}
        </g>
        <g className="tag">
          <rect x={-name.length * 4.6 - 9} y="-62" width={name.length * 9.2 + 18} height="25" rx="7" fill="#1b181c" />
          <text y="-44">{name}</text>
        </g>
      </g>
    </g>
  );
}

interface Props { balls: Ball[]; batting?: string; bowling?: string }

export const Field = memo(function Field({ balls, batting = 'MUM', bowling = 'CHE' }: Props) {
  const last = balls.at(-1);
  const earlier = useMemo(() => {
    if (!last) return [];
    return balls.filter((b) => b.seq < last.seq && b.game === last.game && b.innings === last.innings && b.runsBat > 0)
      .map((b) => ({ ball: b, path: shot(b) }));
  }, [balls, last]);

  const played = last ? shot(last) : null;
  const kind = last ? tone(last) : 'dot';
  const big = kind === 'four' || kind === 'six' || kind === 'wicket';
  const down = `M${RELEASE.x} ${RELEASE.y}L${BAT.x} ${BAT.y}`;
  const pitched = RELEASE.y - BAT.y;
  const [bat, field] = [teamColour(batting), teamColour(bowling)];

  /** The nearest fielder goes after the ball, but does not reach a boundary. */
  const chase = (region: string, home: Point): Point | undefined => {
    if (!last || !played || last.zone !== region) return undefined;
    const effort = last.runsBat >= 4 ? 0.55 : 0.9;
    return { x: (played.end.x - home.x) * effort, y: (played.end.y - home.y) * effort };
  };

  return (
    <svg className={`field ${big ? 'big' : ''}`} viewBox="-80 -96 1360 816" preserveAspectRatio="xMidYMid meet" role="img"
      aria-label={last ? `The ground. Last ball: ${last.commentary}` : 'The ground, before the first ball'}>
      <Stadium cheer={big ? last?.seq : undefined} mood={kind} />

      {last && PAINT[kind] && <text key={`paint${last.seq}`} x={CX} y="478" className={`paint ${kind}`}>{PAINT[kind]}</text>}

      <g className="wheel">
        {earlier.map(({ ball, path }) => path && (
          <path key={ball.seq} d={`M${BAT.x} ${BAT.y}${path.curve}`} className={tone(ball)}>
            <title>{`${ball.label} ${ball.striker}: ${spoken(ball)} to ${ball.zone}`}</title>
          </path>
        ))}
      </g>

      <Player at={{ x: 662, y: 330 }} colour="#f6f4fb" name="Umpire" />
      <Player at={{ x: 600, y: 196 }} colour={field} name="Keeper" />
      <Player at={{ x: 556, y: 188 }} colour={field} name="Slip" />
      {Object.entries(REGIONS).map(([region, { angle, depth }]) => {
        const home = towardsRope(angle, depth);
        return <Player key={region} at={home} colour={field} name={region} move={chase(region, home)} className={kind === 'wicket' ? 'joy' : ''} />;
      })}

      <g key={`stumps${last?.wicket ? last.seq : ''}`} className={last?.wicket ? 'stumps broken' : 'stumps'}>
        <path d="M594 238v-22" /><path d="M600 238v-22" /><path d="M606 238v-22" />
      </g>
      <Player key={`bat${last?.seq}`} at={{ x: 584, y: 252 }} colour={bat} name={last?.score.striker.split(' ').at(-1) ?? 'Striker'} bat className={last ? 'swing' : ''} />
      <Player at={{ x: 634, y: 358 }} colour={bat} name={last?.score.nonStriker.split(' ').at(-1) ?? 'Non-striker'} bat />
      <path className="stumps" d="M594 356v-20M600 356v-20M606 356v-20" />
      <Player key={`bowl${last?.seq}`} at={{ x: 580, y: 366 }} colour={field} name={last?.bowler.split(' ').at(-1) ?? 'Bowler'} className={last ? 'run-up' : ''} />

      {last && (
        <g key={`shot${last.seq}`}>
          {played && big && <path d={`M${BAT.x} ${BAT.y}L${played.end.x.toFixed(1)} ${played.end.y.toFixed(1)}`} pathLength="1" className="shot cast" />}
          {played && <path d={`M${BAT.x} ${BAT.y}${played.curve}`} pathLength="1" className={`shot ${kind}`} />}
          <circle r="8" className="ball" style={{
            offsetPath: `path("${down}${played?.curve ?? ''}")`,
            '--bat': `${played ? (100 * pitched) / (pitched + played.length) : 100}%`,
          } as CSSProperties} />
        </g>
      )}
    </svg>
  );
});
