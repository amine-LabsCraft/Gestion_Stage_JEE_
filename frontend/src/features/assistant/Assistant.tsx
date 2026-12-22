import { useEffect, useRef, useState } from 'react';
import { ArrowUp, CornerDownRight, FileText, RotateCcw, X } from 'lucide-react';
import { useSession } from '../../session/session';
import { ask, type Passage } from './stream';
import './assistant.css';

const welcome = [
  'Combien de candidatures actives sont autorisées ?',
  'Quel est le délai de confirmation ?',
  'Comment est calculée la note du PFE ?',
];
const logo = '/assistant/passage.svg';

interface Turn {
  question: string;
  passages: Passage[];
}

export function Assistant() {
  const { me } = useSession();
  return me ? <Conversation key={me.id} /> : null;
}

function Conversation() {
  const panel = useRef<HTMLDialogElement>(null);
  const field = useRef<HTMLInputElement>(null);
  const messages = useRef<HTMLDivElement>(null);
  const request = useRef<AbortController | null>(null);
  const [turns, setTurns] = useState<Turn[]>([]);
  const [draft, setDraft] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [questions, setQuestions] = useState(welcome);

  useEffect(() => () => request.current?.abort(), []);
  useEffect(() => {
    const area = messages.current;
    if (area) {
      const turn = area.querySelector('.passage-turn:last-child');
      if (turn) {
        const offset = turn.getBoundingClientRect().top - area.getBoundingClientRect().top;
        area.scrollTop += offset - 16;
      } else {
        area.scrollTop = 0;
      }
    }
  }, [turns, questions, error]);

  function clear() {
    request.current?.abort();
    request.current = null;
    setBusy(false);
    setError('');
    setDraft('');
    setTurns([]);
    setQuestions(welcome);
    field.current?.focus();
  }

  async function submit(value: string) {
    const question = value.trim();
    if (!question || request.current) return;
    const controller = new AbortController();
    request.current = controller;
    const previous = turns.slice(-5);
    const passages: Passage[] = [];
    setTurns([...previous, { question, passages: [] }]);
    setDraft('');
    setError('');
    setBusy(true);
    setQuestions([]);
    try {
      const next = await ask(question, !previous.length, controller.signal, (passage) => {
        if (controller.signal.aborted) return;
        passages.push(passage);
        setTurns([...previous, { question, passages: [...passages] }]);
      });
      if (!controller.signal.aborted) setQuestions(next);
    } catch (reason) {
      if (controller.signal.aborted) return;
      setTurns(previous);
      setDraft(question);
      setError(
        reason instanceof Error && !(reason instanceof TypeError)
          ? reason.message
          : 'Connexion interrompue. Vérifiez votre réseau et réessayez.',
      );
    } finally {
      if (request.current === controller) {
        request.current = null;
        setBusy(false);
        if (panel.current?.open) field.current?.focus({ preventScroll: true });
      }
    }
  }

  return (
    <>
      <button
        className="passage-launch"
        aria-label="Ouvrir l’assistant StageENSA"
        aria-haspopup="dialog"
        onClick={() => {
          panel.current?.showModal();
          field.current?.focus();
        }}
      >
        <img src={logo} alt="" width="42" height="42" />
      </button>
      <dialog ref={panel} aria-labelledby="passage-title" className="passage-chat" closedby="any">
        <div className="passage-content">
          <header>
            <img src={logo} width="40" height="40" alt="" />
            <div>
              <h2 id="passage-title">Assistant StageENSA</h2>
              <p>Guide des stages et PFE</p>
            </div>
            <button type="button" onClick={clear} aria-label="Nouvelle conversation" title="Nouvelle conversation">
              <RotateCcw size={18} aria-hidden />
            </button>
            <button type="button" aria-label="Fermer l’assistant" onClick={() => panel.current?.close()}>
              <X size={22} aria-hidden />
            </button>
          </header>
          <div className="passage-messages" ref={messages} role="region" aria-label="Conversation">
            {!turns.length && !error && (
              <div className="passage-welcome">
                <h3>Comment puis-je vous aider&#8239;?</h3>
                <p>Posez une question sur les règles de stage ou consultez les informations de votre dossier.</p>
              </div>
            )}
            <div role="log" aria-label="Messages" aria-live="polite">
              {turns.map((turn, index) => (
                <div className="passage-turn" key={index}>
                  <p className="passage-question">{turn.question.replace(/ \?$/, ' ?')}</p>
                  {turn.passages.map(({ source, text }, i) => (
                    <div key={i} className="passage-excerpt">
                      <p>{text}</p>
                      {source && (
                        <small>
                          <FileText aria-hidden size={14} />
                          {source}
                        </small>
                      )}
                    </div>
                  ))}
                </div>
              ))}
            </div>
            {busy && (
              <p className="muted" role="status">
                Recherche dans les sources…
              </p>
            )}
            {error && (
              <p className="passage-error" role="alert">
                {error}
              </p>
            )}
            {questions.length > 0 && (
              <div className="passage-next">
                <strong>{turns.length ? 'Pour aller plus loin' : 'Questions fréquentes'}</strong>
                {questions.map((q) => (
                  <button type="button" key={q} onClick={() => void submit(q)}>
                    <CornerDownRight size={16} aria-hidden />
                    <span>{q.replace(/ \?$/, ' ?')}</span>
                  </button>
                ))}
              </div>
            )}
          </div>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              void submit(draft);
            }}
          >
            <div>
              <input
                aria-label="Votre question"
                placeholder="Votre question…"
                value={draft}
                ref={field}
                maxLength={500}
                readOnly={busy}
                onChange={(e) => setDraft(e.target.value)}
              />
              <button type="submit" disabled={!draft.trim() || busy} aria-label="Envoyer la question">
                <ArrowUp aria-hidden size={21} />
              </button>
            </div>
          </form>
        </div>
      </dialog>
    </>
  );
}
