interface Recognition extends EventTarget {
  lang: string; interimResults: boolean; start(): void; stop(): void;
  onresult: ((e: { results: { [i: number]: { [j: number]: { transcript: string } } } }) => void) | null;
  onerror: ((e: { error: string }) => void) | null;
  onend: (() => void) | null;
}
type RecognitionClass = new () => Recognition;

const Speech: RecognitionClass | undefined = (window as never as Record<string, RecognitionClass>).SpeechRecognition
  ?? (window as never as Record<string, RecognitionClass>).webkitSpeechRecognition;

/** Chrome, Edge and Safari have this. Where it is missing, the microphone button is not shown. */
export const canListen = !!Speech;

export function listen(onText: (text: string) => void, onEnd: (problem?: string) => void) {
  const mic = new Speech!();
  let problem: string | undefined;
  mic.lang = 'en-IN';
  mic.interimResults = false;
  mic.onresult = (e) => onText(e.results[0]![0]!.transcript);
  mic.onerror = (e) => {
    problem = e.error === 'not-allowed' ? 'Allow the microphone in your browser to ask by voice.' : 'I did not catch that. Try again.';
  };
  mic.onend = () => onEnd(problem);
  mic.start();
  return () => mic.stop();
}

export function speak(text: string) {
  if (!('speechSynthesis' in window)) return;
  speechSynthesis.cancel();
  const words = new SpeechSynthesisUtterance(text);
  words.lang = 'en-IN';
  speechSynthesis.speak(words);
}
