// Small cards lean towards the pointer, as if they were solid. The long reading panels stay still, and so
// does everything while the page scrolls: cards sliding under a resting pointer must not react to it.
const LEANS = '.scoreboard, .predict, .over-strip, .graph, a.match-card';
const SETTLE_MS = 140;

export function startTilt() {
  if (!matchMedia('(hover: hover)').matches) return;
  let card: HTMLElement | null = null;
  let frame = 0;

  const rest = () => {
    card?.style.removeProperty('--lean-x');
    card?.style.removeProperty('--lean-y');
    card = null;
  };

  addEventListener('pointermove', (e) => {
    cancelAnimationFrame(frame);
    frame = requestAnimationFrame(() => {
      const under = e.target instanceof Element ? e.target.closest<HTMLElement>(LEANS) : null;
      if (under !== card) rest();
      if (!under || document.documentElement.dataset.motion === 'off') return;
      card = under;
      const box = under.getBoundingClientRect();
      // A tall card leans less, so its far edge does not swing about while someone is reading.
      const most = Math.min(7, 2200 / Math.max(box.width, box.height));
      under.style.setProperty('--lean-y', `${((e.clientX - box.left) / box.width - 0.5) * 2 * most}deg`);
      under.style.setProperty('--lean-x', `${(0.5 - (e.clientY - box.top) / box.height) * 2 * most}deg`);
    });
  }, { passive: true });
  document.documentElement.addEventListener('pointerleave', rest);

  let settled = 0;
  addEventListener('scroll', () => {
    cancelAnimationFrame(frame);
    rest();
    document.documentElement.dataset.scrolling = '';
    clearTimeout(settled);
    settled = window.setTimeout(() => { delete document.documentElement.dataset.scrolling; }, SETTLE_MS);
  }, { passive: true });
}
