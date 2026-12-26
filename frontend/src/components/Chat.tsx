import { useEffect, useRef, useState, type FormEvent } from 'react';
import { messageOf } from '../lib/api';
import { useSession } from '../lib/session';
import type { ChatMessage } from '../lib/types';
import { CardHead } from './CardHead';

const RECENT = 6;
const clock = (iso: string) => new Date(iso).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });

export function Chat({ matchId, messages, online }: { matchId: string; messages: ChatMessage[]; online: boolean }) {
  const { user, authed, openDialog } = useSession();
  const [all, setAll] = useState(false);
  const [text, setText] = useState('');
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);
  const list = useRef<HTMLOListElement>(null);
  const atBottom = useRef(true);

  // Follow new messages, unless the fan has scrolled up to read.
  useEffect(() => {
    if (atBottom.current && list.current) list.current.scrollTop = list.current.scrollHeight;
  }, [messages]);

  const send = async (e: FormEvent) => {
    e.preventDefault();
    if (!user) return openDialog();
    if (!text.trim()) return;
    setSending(true);
    setError('');
    try {
      await authed(`/api/matches/${matchId}/chat`, { text });
      setText('');
      atBottom.current = true;
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setSending(false);
    }
  };

  return (
    <section className="panel glass chat" aria-labelledby="chat-title">
      <CardHead icon="chat" id="chat-title" title="Fan chat" note="Abusive messages are blocked" />
      {!all && messages.length > RECENT && <button className="button more" onClick={() => setAll(true)}>Show earlier messages</button>}
      <ol ref={list} className="scroll" tabIndex={0} role="log" aria-label="Messages"
        onScroll={(e) => {
          const el = e.currentTarget;
          atBottom.current = el.scrollHeight - el.scrollTop - el.clientHeight < 40;
        }}>
        {messages.length === 0 && <li className="empty">No messages yet. Say something about that last ball.</li>}
        {(all ? messages : messages.slice(-RECENT)).map((m) => (
          <li key={m.id} className={m.userId === user?.id ? 'me' : ''}>
            <span className="avatar" aria-hidden="true">{m.name.slice(0, 1).toUpperCase()}</span>
            <div className="bubble">
              <p className="author"><b>{m.userId === user?.id ? 'You' : m.name}</b> <time dateTime={m.createdAt}>{clock(m.createdAt)}</time></p>
              <p>{m.text}</p>
            </div>
          </li>
        ))}
      </ol>
      <p role="alert" className="error">{error}</p>
      <form className="compose" onSubmit={send}>
        <label className="sr-only" htmlFor="chat-text">Message</label>
        <input id="chat-text" value={text} maxLength={280} onChange={(e) => setText(e.target.value)} autoComplete="off"
          placeholder={user ? 'Message the stands' : 'Log in to chat'} />
        <button className="button primary" disabled={sending || !online}>Send</button>
      </form>
    </section>
  );
}
