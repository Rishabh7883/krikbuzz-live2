import { useEffect, useRef, useState, type FormEvent } from 'react';
import { messageOf } from '../lib/api';
import { useSession } from '../lib/session';
import { canListen, listen, speak } from '../lib/speech';
import { CardHead } from './CardHead';

interface Answer { answer: string; source: 'scorebook' | 'ai' | 'refused'; facts: string[] }
interface Exchange { id: number; question: string; reply?: Answer; error?: string }

const SOURCE = { scorebook: 'From the scorebook', ai: 'AI, checked against the scorebook', refused: 'Not in the scorebook' };
const IDEAS = ['Who is the top scorer?', 'Who is the best bowler?', 'Which over went for the most runs?'];

export function Ask({ matchId, online }: { matchId: string; online: boolean }) {
  const { user, authed, openDialog } = useSession();
  const [log, setLog] = useState<Exchange[]>([]);
  const [text, setText] = useState('');
  const [listening, setListening] = useState(false);
  const [micProblem, setMicProblem] = useState('');
  const stop = useRef<() => void>(() => {});
  const end = useRef<HTMLDivElement>(null);
  const busy = log.some((x) => !x.reply && !x.error);

  useEffect(() => {
    end.current?.parentElement?.scrollTo({ top: end.current.offsetTop });
  }, [log]);

  const ask = async (question: string, aloud = false) => {
    if (!user) return openDialog();
    if (!question.trim() || busy) return;
    const id = Date.now();
    const update = (part: Partial<Exchange>) => setLog((l) => l.map((x) => (x.id === id ? { ...x, ...part } : x)));
    setLog((l) => [...l.slice(-3), { id, question }]);
    setText('');
    try {
      const reply = await authed<Answer>(`/api/matches/${matchId}/ask`, { question });
      update({ reply });
      if (aloud) speak(reply.answer);
    } catch (e) {
      update({ error: messageOf(e) });
    }
  };

  const toggleMic = () => {
    if (!user) return openDialog();
    if (listening) return stop.current();
    setMicProblem('');
    setListening(true);
    stop.current = listen((heard) => ask(heard, true), (problem) => {
      setListening(false);
      setMicProblem(problem ?? '');
    });
  };

  return (
    <section className="panel glass ask" aria-labelledby="ask-title">
      <CardHead icon="ask" id="ask-title" title="Ask the match" note="Answers come only from this scorebook" />
      <div className="scroll" aria-live="polite">
        {log.length === 0 && (
          <div className="ideas">
            {IDEAS.map((q) => <button key={q} className="button quiet" disabled={!online} onClick={() => ask(q)}>{q}<span aria-hidden="true">→</span></button>)}
          </div>
        )}
        {log.map((x) => (
          <div key={x.id} className="exchange">
            <p className="question">{x.question}</p>
            {x.error ? <p className="error">{x.error}</p> : !x.reply ? <p className="muted">Checking the scorebook…</p> : (
              <div className={`answer ${x.reply.source}`}>
                <p>{x.reply.answer}</p>
                <span className="badge">{SOURCE[x.reply.source]}</span>
                {x.reply.facts.length > 0 && (
                  <details><summary>What this is based on</summary><ul>{x.reply.facts.map((f) => <li key={f}>{f}</li>)}</ul></details>
                )}
              </div>
            )}
          </div>
        ))}
        <div ref={end} />
      </div>
      <p role="alert" className="error">{micProblem}</p>
      <form className="compose" onSubmit={(e: FormEvent) => { e.preventDefault(); ask(text); }}>
        <label className="sr-only" htmlFor="ask-text">Your question</label>
        <input id="ask-text" value={text} maxLength={300} onChange={(e) => setText(e.target.value)} autoComplete="off"
          placeholder={listening ? 'Listening…' : user ? 'Ask about this match' : 'Log in to ask'} />
        {canListen && (
          <button type="button" className={`button mic ${listening ? 'on' : ''}`} onClick={toggleMic} disabled={!online || busy} aria-pressed={listening}
            aria-label={listening ? 'Stop listening' : 'Ask by voice'}>
            <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><rect x="9" y="3" width="6" height="11" rx="3" /><path d="M5 11a7 7 0 0 0 14 0M12 18v3" /></svg>
          </button>
        )}
        <button className="button primary" disabled={busy || !online}>Ask</button>
      </form>
    </section>
  );
}
