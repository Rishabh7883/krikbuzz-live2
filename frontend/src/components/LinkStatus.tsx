import { useEffect } from 'react';
import type { Link } from '../lib/useMatch';

interface Props { link: Link; viewers: number; caughtUp: number; clearCaughtUp: () => void; dropConnection: (ms: number) => void }

const TEXT: Record<Link, string> = { connecting: 'Connecting', live: 'Live', offline: 'Offline, reconnecting' };

export function LinkStatus({ link, viewers, caughtUp, clearCaughtUp, dropConnection }: Props) {
  useEffect(() => {
    if (!caughtUp) return;
    const timer = setTimeout(clearCaughtUp, 6_000);
    return () => clearTimeout(timer);
  }, [caughtUp, clearCaughtUp]);

  return (
    <div className="link-status">
      <span className={`state ${link}`} role="status">
        {caughtUp > 0 && link === 'live' ? `Caught up on ${caughtUp} missed ball${caughtUp === 1 ? '' : 's'}` : TEXT[link]}
      </span>
      {link === 'live' && <span className="muted">{viewers} watching</span>}
      {link === 'live' && <button className="link small" onClick={() => dropConnection(10_000)}>Drop my signal for 10 seconds</button>}
    </div>
  );
}
