import type { ReactNode } from 'react';

const ICONS = {
  ball: <><circle cx="12" cy="12" r="8.5" /><path d="M8.5 4.5c2.5 4.5 2.5 10.5 0 15M15.5 4.5c-2.5 4.5-2.5 10.5 0 15" /></>,
  card: <><rect x="4" y="3.5" width="16" height="17" rx="2.5" /><path d="M8 8.5h8M8 12.5h8M8 16.5h5" /></>,
  ask: <><circle cx="12" cy="12" r="8.5" /><path d="M9.5 9.5a2.5 2.5 0 1 1 3.6 2.2c-.8.4-1.1.9-1.1 1.8M12 16.5v.1" /></>,
  chat: <path d="M4 5.5h16v11H11l-4.5 3.5v-3.5H4z" />,
  trophy: <path d="M8 4h8v5a4 4 0 0 1-8 0zM8 5.5H4.5c0 3 1.3 4.5 3.5 4.5M16 5.5h3.5c0 3-1.3 4.5-3.5 4.5M12 13v4M8.5 20h7M10 17h4" />,
  bars: <path d="M5 20v-7M12 20V5M19 20v-10" />,
  target: <><circle cx="12" cy="12" r="8.5" /><circle cx="12" cy="12" r="4" /><path d="M12 12h.1" /></>,
};

interface Props { icon: keyof typeof ICONS; id: string; title: string; note?: ReactNode; children?: ReactNode }

/** The same header on every card: what it is, one line about now, and its controls. */
export function CardHead({ icon, id, title, note, children }: Props) {
  return (
    <header className="card-head">
      <span className="card-icon">
        <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{ICONS[icon]}</svg>
      </span>
      <div className="card-title"><h2 id={id}>{title}</h2>{note && <p>{note}</p>}</div>
      {children}
    </header>
  );
}
