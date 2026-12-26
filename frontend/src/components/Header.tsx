import { Link } from 'react-router';
import { useMotion } from '../lib/motion';
import { useSession } from '../lib/session';

export function Header() {
  const { user, logout, openDialog } = useSession();
  const motion = useMotion();
  return (
    <header className="header">
      <Link to="/" className="brand"><img src="/icon.svg" alt="" width="30" height="30" />Krikbuzz Live</Link>
      <div className="who">
        <button className="button quiet motion" aria-pressed={motion.on} aria-label="Animations" title="Animations" onClick={motion.toggle}>
          <svg viewBox="0 0 20 20" width="18" height="18" aria-hidden="true" fill="currentColor">
            {motion.on ? <path d="M4 3h4v14H4zM12 3h4v14h-4z" /> : <path d="M5 2.5 17 10 5 17.5z" />}
          </svg>
          <span>Animations {motion.on ? 'on' : 'off'}</span>
        </button>
        {user && <span className="who-name">{user.name}</span>}
        {user
          ? <button className="button quiet" onClick={logout}>Log out</button>
          : <button className="button" onClick={openDialog}>Log in</button>}
      </div>
    </header>
  );
}
