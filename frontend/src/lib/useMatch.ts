import { useCallback, useEffect, useRef, useState } from 'react';
import { api, ApiError, messageOf, WS_URL } from './api';
import { applyBall, fromServer, type MatchState } from './matchState';
import type { Ball, ChatMessage, MatchDetail, Rank, ServerMessage } from './types';

export type Link = 'connecting' | 'live' | 'offline';

export interface OverResult { game: number; innings: number; over: number; runs: number }

const savedKey = (id: string) => `krikbuzz.match.${id}`;
/** The server sends something at least every 10 seconds, so a longer silence means the link is dead. */
const SILENCE_MS = 25_000;

/** Loads a match, then keeps it live. After any drop it resumes from the last ball it has. */
export function useMatch(id: string) {
  const [state, setState] = useState<MatchState | null>(null);
  const [link, setLink] = useState<Link>('connecting');
  const [error, setError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);
  const [viewers, setViewers] = useState(0);
  const [caughtUp, setCaughtUp] = useState(0);
  const [overResult, setOverResult] = useState<OverResult | null>(null);
  /** The newest state, readable from socket callbacks that were created earlier. */
  const latest = useRef<MatchState | null>(null);
  const drop = useRef<(ms: number) => void>(() => {});

  const commit = useCallback((next: MatchState) => {
    latest.current = next;
    setState(next);
  }, []);

  useEffect(() => {
    let stopped = false, attempt = 0, lastHeard = 0, missedUpTo = 0, missed = 0;
    let socket: WebSocket | null = null;
    let retry: ReturnType<typeof setTimeout> | undefined;
    let pausedUntil = 0;

    const load = async () => {
      const path = `/api/matches/${encodeURIComponent(id)}`;
      const detail = await api<MatchDetail>(path);
      const [{ balls }, { messages }, { leaderboard }] = await Promise.all([
        api<{ balls: Ball[] }>(`${path}/balls?since=${Math.max(0, detail.match.lastSeq - 130)}`),
        api<{ messages: ChatMessage[] }>(`${path}/chat`),
        api<{ leaderboard: Rank[] }>(`${path}/leaderboard`),
      ]);
      if (stopped) return;
      setViewers(detail.match.viewers);
      commit(fromServer(detail, balls, messages, leaderboard));
    };

    const later = () => {
      if (stopped) return;
      setLink('offline');
      clearTimeout(retry);
      // 0.5s, 1s, 2s ... 15s, with jitter so that every fan does not return at the same instant.
      const wait = Math.min(15_000, 500 * 2 ** attempt++) * (0.5 + Math.random() / 2);
      retry = setTimeout(open, Math.max(wait, pausedUntil - Date.now()));
    };

    const open = async () => {
      clearTimeout(retry);
      if (stopped) return;
      try {
        if (!latest.current || latest.current === restored) await load();
      } catch (e) {
        if (stopped) return;
        if (e instanceof ApiError && e.status === 404) return setNotFound(true);
        setError(messageOf(e));
        return later();
      }
      if (stopped || !latest.current) return;
      setError(null);

      const since = latest.current.match.lastSeq;
      const ws = new WebSocket(`${WS_URL}/ws?matchId=${encodeURIComponent(id)}&since=${since}`);
      socket = ws;
      lastHeard = Date.now();
      ws.onmessage = (event) => {
        lastHeard = Date.now();
        receive(JSON.parse(event.data));
      };
      ws.onclose = () => {
        if (socket !== ws) return;
        socket = null;
        later();
      };
    };

    const receive = (message: ServerMessage) => {
      const now = latest.current;
      if (!now) return;
      switch (message.type) {
        case 'hello':
          attempt = 0;
          setLink('live');
          setViewers(message.viewers);
          missedUpTo = message.lastSeq;
          missed = 0;
          break;
        case 'pulse':
          setViewers(message.viewers);
          break;
        case 'ball': {
          const next = applyBall(now, message);
          if (!next) {
            load().catch(() => socket?.close());
          } else if (next !== now) {
            commit(next);
            if (message.seq <= missedUpTo) missed++;
            if (message.seq === missedUpTo) setCaughtUp(missed);
          }
          break;
        }
        case 'chat':
          if (!now.chat.some((m) => m.id === message.message.id)) commit({ ...now, chat: [...now.chat, message.message].slice(-100) });
          break;
        case 'over_result':
          commit({ ...now, leaderboard: message.leaderboard });
          setOverResult({ game: message.game, innings: message.innings, over: message.over, runs: message.runs });
          break;
        case 'summary':
          commit({ ...now, summaries: [message.summary, ...now.summaries].slice(0, 2) });
      }
    };

    /** What was on screen last time, shown at once and kept when there is no network. */
    let restored: MatchState | null = null;
    try {
      restored = JSON.parse(localStorage.getItem(savedKey(id)) ?? 'null');
    } catch {
      // Unreadable: carry on without it.
    }
    latest.current = restored;
    setState(restored);
    setNotFound(false);
    setLink('connecting');
    open();

    const watchdog = setInterval(() => {
      if (socket && Date.now() - lastHeard > SILENCE_MS) socket.close();
    }, 5_000);
    const save = setInterval(() => {
      const s = latest.current;
      if (s && s !== restored) {
        try {
          localStorage.setItem(savedKey(id), JSON.stringify({ ...s, balls: s.balls.slice(-30), chat: s.chat.slice(-20) }));
        } catch {
          // Storage is full or blocked. Only the offline scorecard is lost.
        }
      }
    }, 5_000);
    const wake = () => {
      if (!socket && document.visibilityState === 'visible' && Date.now() > pausedUntil) {
        attempt = 0;
        open();
      }
    };
    const lost = () => socket?.close();
    addEventListener('online', wake);
    addEventListener('offline', lost);
    document.addEventListener('visibilitychange', wake);

    drop.current = (ms) => {
      pausedUntil = Date.now() + ms;
      socket?.close();
    };

    return () => {
      stopped = true;
      clearTimeout(retry);
      clearInterval(watchdog);
      clearInterval(save);
      removeEventListener('online', wake);
      removeEventListener('offline', lost);
      document.removeEventListener('visibilitychange', wake);
      socket?.close();
    };
  }, [id, commit]);

  return {
    state, link, error, notFound, viewers, caughtUp, overResult,
    clearCaughtUp: useCallback(() => setCaughtUp(0), []),
    /** Cuts the connection on purpose, to show that no ball is lost. */
    dropConnection: useCallback((ms: number) => drop.current(ms), []),
  };
}
