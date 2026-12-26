import { useState } from 'react';

// Starts from the system's "reduce motion" setting. A choice made in the header wins and is remembered.
const KEY = 'krikbuzz.motion';

function initial(): boolean {
  try {
    const saved = localStorage.getItem(KEY);
    if (saved) return saved === 'on';
  } catch { /* storage blocked: follow the system */ }
  return !matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/** styles.css switches every animation off under data-motion="off". */
const apply = (on: boolean) => { document.documentElement.dataset.motion = on ? 'on' : 'off'; };

export const startMotion = () => apply(initial());

export function useMotion() {
  const [on, setOn] = useState(initial);
  const toggle = () => {
    apply(!on);
    setOn(!on);
    try { localStorage.setItem(KEY, on ? 'off' : 'on'); } catch { /* lasts until the page closes */ }
  };
  return { on, toggle };
}
