import { memo } from 'react';
import type { Tone } from '../lib/matchState';

// Everything that does not move with the ball: stands, crowd, boards, turf and pitch. Solid colours only: depth comes from walls, steps and shadows.
const CX = 600, CY = 300, RX = 560, RY = 262;

const SEATS = ['#ffc72c', '#38a0ff', '#1fd3c6', '#ff7a59', '#f6f4fb'];
/** Rows of spectators: how far outside the rope they sit. */
const ROWS = [30, 42, 54, 66];

const ring = (out: number) => ({ cx: CX, cy: CY, rx: RX + out, ry: RY + out * 0.88 });

function Tower({ x, y }: { x: number; y: number }) {
  return (
    <g transform={`translate(${x} ${y})`} className="tower">
      <path d="M0 0V-46" stroke="#bdb6ae" strokeWidth="8" /><path d="M3 0V-46" stroke="#6f675f" strokeWidth="3" />
      <path d="M37-80l9 7v34H-28l-9-5h74z" fill="#544c45" />
      <rect x="-37" y="-80" width="74" height="36" rx="5" fill="#141114" stroke="#bdb6ae" strokeWidth="2" />
      {[0, 1, 2, 3, 4, 5, 6, 7].map((i) => <circle key={i} className="lamp" cx={-26 + (i % 4) * 17.3} cy={i < 4 ? -70 : -55} r="5.5" />)}
    </g>
  );
}

export const Stadium = memo(function Stadium({ cheer, mood }: { cheer?: number; mood: Tone }) {
  return (
    <>
      <defs>
        <pattern id="mown" width="112" height="600" x="40" patternUnits="userSpaceOnUse"><rect width="56" height="600" fill="#2c9a53" /></pattern>
        <pattern id="crossmown" width="1200" height="84" y="38" patternUnits="userSpaceOnUse"><rect width="1200" height="42" fill="#fff" opacity=".05" /></pattern>
        <clipPath id="oval"><ellipse {...ring(0)} /></clipPath>
      </defs>

      {/* The bowl stands up from the page: a shadow, then an outer wall with pillars, then the seats. */}
      <ellipse {...ring(92)} cy={CY + 62} fill="#000" opacity=".3" />
      <ellipse {...ring(82)} cy={CY + 52} fill="#000" opacity=".45" />
      <Tower x={300} y={14} /><Tower x={900} y={14} />
      <path d={`M${CX - RX - 76} ${CY}v36a${RX + 76} ${RY + 67} 0 0 0 ${2 * (RX + 76)} 0v-36z`} fill="#26201c" />
      <path d={`M${CX - RX - 76} ${CY + 18}a${RX + 76} ${RY + 67} 0 0 0 ${2 * (RX + 76)} 0`} fill="none" stroke="#7a6552" strokeWidth="36" strokeDasharray="7 41" />
      <path d={`M${CX - RX - 76} ${CY + 36}a${RX + 76} ${RY + 67} 0 0 0 ${2 * (RX + 76)} 0`} fill="none" stroke="#0c0a08" strokeWidth="5" />

      {/* Stands, two tiers with aisles. The crowd is dotted lines: thousands of people in a few shapes. */}
      <ellipse {...ring(76)} fill="#141114" />
      <ellipse {...ring(72)} fill="#3d352f" />
      {/* The upper tier drops to the lower one in a dark step. */}
      <ellipse {...ring(50)} cy={CY + 5} fill="#15110e" />
      <ellipse {...ring(46)} cy={CY + 5} fill="#51463d" />
      <g key={`crowd${cheer ?? ''}`} className={cheer ? 'crowd cheer' : 'crowd'}>
        {ROWS.map((out, row) => (
          <g key={out} style={{ animationDelay: `${row * 70}ms` }}>
            {SEATS.map((colour, i) => (
              <ellipse key={colour} {...ring(out)} fill="none" stroke={colour} strokeWidth="7" strokeLinecap="round"
                strokeDasharray={`0 ${SEATS.length * 11 + (i % 2) * 11}`} strokeDashoffset={-(i * 11 + row * 17)} />
            ))}
          </g>
        ))}
      </g>
      <ellipse {...ring(74)} fill="none" stroke="#e8b98c" strokeWidth="3" />
      <ellipse {...ring(49)} fill="none" stroke="#a88a6c" strokeWidth="3" />
      <ellipse {...ring(51)} fill="none" stroke="#141114" strokeWidth="50" strokeDasharray="5 168" />

      {/* Advertising boards, standing up, then the outfield. */}
      <ellipse {...ring(15)} cy={CY + 7} fill="none" stroke="#080605" strokeWidth="15" />
      <ellipse {...ring(15)} fill="#1c7a41" stroke="#141114" strokeWidth="14" />
      <ellipse {...ring(15)} fill="none" stroke="#ffc72c" strokeWidth="9" strokeDasharray="78 234" />
      <ellipse {...ring(15)} fill="none" stroke="#f6f4fb" strokeWidth="9" strokeDasharray="78 234" strokeDashoffset="-78" />
      <ellipse {...ring(15)} fill="none" stroke="#ff5c4d" strokeWidth="9" strokeDasharray="78 234" strokeDashoffset="-156" />
      <ellipse {...ring(15)} fill="none" stroke="#38c6ff" strokeWidth="9" strokeDasharray="78 234" strokeDashoffset="-234" />
      <g clipPath="url(#oval)">
        <rect width="1200" height="600" fill="#35a95d" />
        <rect width="1200" height="600" fill="url(#mown)" />
        <rect width="1200" height="600" fill="url(#crossmown)" />
        {/* The far stand and boards throw shade on the grass. */}
        <ellipse {...ring(6)} cy={CY + 22} fill="none" stroke="#0b3d1f" strokeWidth="46" opacity=".38" />
        <ellipse {...ring(6)} cy={CY + 10} fill="none" stroke="#0b3d1f" strokeWidth="24" opacity=".45" />
        {/* Light falling from the two towers. */}
        <path d="M290 0 40 600h620zM910 0l250 600H540z" fill="#fff6d2" opacity=".075" />
      </g>
      <rect x="548" y="22" width="104" height="17" rx="3" fill="#f6f4fb" stroke="#141114" strokeWidth="2" />
      <rect x="548" y="562" width="104" height="17" rx="3" fill="#f6f4fb" stroke="#141114" strokeWidth="2" />

      {/* The rope: padded cushions with a sponsor's colour in every other gap. */}
      <g key={`rope${cheer ?? ''}`} className={cheer && mood !== 'wicket' ? 'rope struck' : 'rope'}>
        <ellipse {...ring(-3)} cy={CY + 5} fill="none" stroke="#0b3d1f" strokeWidth="7" opacity=".6" />
        <ellipse {...ring(-3)} fill="none" stroke="#fff" strokeWidth="6" />
        <ellipse {...ring(-3)} fill="none" stroke="#ff5c4d" strokeWidth="6" strokeDasharray="16 32" />
      </g>

      {/* Inner circle, marked with discs as it is on a real ground. */}
      <ellipse cx={CX} cy={CY} rx="272" ry="138" fill="#fff" opacity=".07" />
      <ellipse cx={CX} cy={CY} rx="272" ry="138" fill="none" stroke="#fff" strokeWidth="6" strokeLinecap="round" strokeDasharray="0 26" />

      {/* The square: old strips either side of today's pitch. */}
      <path d="M500 222h200l16 160H484z" fill="#3fb868" />
      <path d="M524 226h22l-6 152h-26zM654 226h22l10 152h-26z" fill="#8fbf6a" />
      <path d="M572 384h56v7h-56z" fill="#7d6233" /><path d="M620 222l8 162v7l9-3-9-160z" fill="#0b3d1f" opacity=".45" />
      <path d="M580 222h40l8 162h-56z" fill="#b9975a" />
      <path d="M584 226h32l7 154h-46z" fill="#e3c98d" />
      <g fill="#c9a968"><ellipse cx="592" cy="258" rx="6" ry="4" /><ellipse cx="609" cy="262" rx="5" ry="3" /><ellipse cx="590" cy="338" rx="7" ry="4" /><ellipse cx="611" cy="342" rx="6" ry="4" /><ellipse cx="601" cy="290" rx="8" ry="4" /></g>
      <g stroke="#fff" strokeWidth="2.5" fill="none">
        <path d="M574 239h52M568 250h64M579 230v24M621 230v24" />
        <path d="M570 356h60M564 344h72M573 340v28M627 340v28" />
      </g>
    </>
  );
});
