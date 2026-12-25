import { useEffect, useRef, useState, type FormEvent } from 'react';
import { messageOf } from '../lib/api';
import { useSession } from '../lib/session';

export function AuthDialog() {
  const { dialogOpen, closeDialog, enter } = useSession();
  const dialog = useRef<HTMLDialogElement>(null);
  const [mode, setMode] = useState<'login' | 'signup'>('signup');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  // The native dialog brings focus trapping and Escape with it.
  useEffect(() => {
    if (dialogOpen) dialog.current?.showModal();
    else dialog.current?.close();
    setError('');
  }, [dialogOpen]);

  const submit = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await enter(mode, Object.fromEntries(new FormData(e.currentTarget)));
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  };

  const signup = mode === 'signup';
  return (
    <dialog ref={dialog} className="auth glass" onClose={closeDialog} aria-labelledby="auth-title"
      onClick={(e) => e.target === dialog.current && closeDialog()}>
      <form onSubmit={submit} key={mode}>
        <h2 id="auth-title">{signup ? 'Create your fan account' : 'Log in'}</h2>
        <p className="muted">You need an account to predict, chat and ask the match.</p>
        {signup && (
          <label>Display name<input name="name" required maxLength={40} autoComplete="nickname" /></label>
        )}
        <label>Email<input name="email" type="email" required autoComplete="email" /></label>
        <label>Password
          <input name="password" type="password" required minLength={signup ? 8 : 1} maxLength={72}
            autoComplete={signup ? 'new-password' : 'current-password'} aria-describedby={signup ? 'pw-hint' : undefined} />
        </label>
        {signup && <p id="pw-hint" className="muted small">At least 8 characters.</p>}
        <p role="alert" className="error">{error}</p>
        <button className="button primary" disabled={busy}>{busy ? 'One moment…' : signup ? 'Create account' : 'Log in'}</button>
        <button type="button" className="link" onClick={() => setMode(signup ? 'login' : 'signup')}>
          {signup ? 'I already have an account' : 'Create a new account'}
        </button>
      </form>
      <button className="close" onClick={closeDialog} aria-label="Close">×</button>
    </dialog>
  );
}
