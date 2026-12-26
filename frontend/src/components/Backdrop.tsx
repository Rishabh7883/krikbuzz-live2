/** Seating blocks behind the page, in darker shades of the cards. They give the frosted cards something to blur. */
export function Backdrop() {
  const block = (r: number, colour: string, from: number, length: number) => (
    <circle key={`${r}-${from}`} cx="800" cy="120" r={r} fill="none" stroke={colour} strokeWidth="104" pathLength="360"
      strokeDasharray={`${length} ${360 - length}`} strokeDashoffset={-from} />
  );
  return (
    <svg className="backdrop" viewBox="0 0 1600 1000" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
      <rect width="1600" height="1000" fill="#110f0e" />
      {/* Terraces: each step has a dark riser under its lit edge. */}
      {[360, 600, 840, 1080].map((r) => <circle key={`riser${r}`} cx="800" cy="142" r={r} fill="none" stroke="#080706" strokeWidth="104" />)}
      {[360, 600, 840, 1080].map((r) => <circle key={r} cx="800" cy="120" r={r} fill="none" stroke="#1a1715" strokeWidth="104" />)}
      {block(480, '#2b2521', 20, 34)}
      {block(720, '#3a2a1e', 8, 26)}
      {block(720, '#4a2f1b', 122, 30)}
      {block(960, '#2b2521', 92, 24)}
      {block(960, '#3a2a1e', 142, 22)}
      {block(1080, '#2b2521', 14, 24)}
    </svg>
  );
}
