import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react';
import { api, ApiError } from './api';
import type { User } from './types';

interface Session { token: string; user: User }
interface SessionContext {
  user: User | null;
  /** Calls the API as this fan. An expired token logs them out. */
  authed: <T>(path: string, body?: unknown) => Promise<T>;
  enter: (path: 'login' | 'signup', body: object) => Promise<void>;
  logout: () => void;
  dialogOpen: boolean;
  openDialog: () => void;
  closeDialog: () => void;
}

const KEY = 'krikbuzz.session';
const Context = createContext<SessionContext | null>(null);

function saved(): Session | null {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? 'null');
  } catch {
    return null;
  }
}

export function SessionProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(saved);
  const [dialogOpen, setDialogOpen] = useState(false);
  const token = session?.token;

  const store = useCallback((next: Session | null) => {
    if (next) localStorage.setItem(KEY, JSON.stringify(next));
    else localStorage.removeItem(KEY);
    setSession(next);
  }, []);

  const authed = useCallback(async <T,>(path: string, body?: unknown) => {
    try {
      return await api<T>(path, { token, body });
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        store(null);
        // Only for something the fan just did, never for a background refresh.
        if (body !== undefined) setDialogOpen(true);
      }
      throw e;
    }
  }, [token, store]);

  const value = useMemo<SessionContext>(() => ({
    user: session?.user ?? null,
    authed,
    enter: async (path, body) => {
      store(await api<Session>(`/api/auth/${path}`, { body }));
      setDialogOpen(false);
    },
    logout: () => store(null),
    dialogOpen,
    openDialog: () => setDialogOpen(true),
    closeDialog: () => setDialogOpen(false),
  }), [session, authed, store, dialogOpen]);

  return <Context value={value}>{children}</Context>;
}

export function useSession() {
  const session = useContext(Context);
  if (!session) throw new Error('useSession needs a SessionProvider');
  return session;
}
