import { type MouseEvent, type ReactNode, useEffect, useId, useRef } from 'react';
import { FileDown } from 'lucide-react';
import { Link } from 'react-router-dom';
import { ApiError } from '../api/client';
import { status, type StatusKind } from '../lib/labels';
import type { Loadable } from '../lib/hooks';
import { fileSize } from '../lib/format';

export function Badge({ kind, value }: { kind: StatusKind; value: string | null | undefined }) {
  const s = status(kind, value);
  return <span className={`badge ${s.tone === 'ok' ? '' : s.tone}`}>{s.label}</span>;
}

export function Tag({ tone = 'ok', children }: { tone?: 'ok' | 'wait' | 'inactive' | 'danger'; children: ReactNode }) {
  return <span className={`badge ${tone === 'ok' ? '' : tone}`}>{children}</span>;
}

export function PageIntro({
  title,
  scope,
  text,
  actions,
  back,
}: {
  title: string;
  scope?: string;
  text?: ReactNode;
  actions?: ReactNode;
  back?: { to: string; label: string };
}) {
  useEffect(() => {
    document.title = `${title} · StageENSA`;
  }, [title]);
  return (
    <div className="intro">
      <div>
        {back && (
          <Link className="back" to={back.to}>
            ← {back.label}
          </Link>
        )}
        <h1>{title}</h1>
        {scope && <p className="scope">{scope}</p>}
        {text && <p>{text}</p>}
      </div>
      {actions && <div className="intro-actions">{actions}</div>}
    </div>
  );
}

/** Place le focus sur une zone de la page. L’adresse reste inchangée : le retour à la liste d’origine est conservé. */
export function jumpTo(event: MouseEvent<HTMLAnchorElement>, id: string) {
  const target = document.getElementById(id);
  if (!target || event.ctrlKey || event.metaKey || event.shiftKey) return;
  event.preventDefault();
  target.focus({ preventScroll: true });
  const align = () =>
    target.scrollIntoView?.({ block: target.matches('input, select, textarea') ? 'center' : 'start' });
  align();
  // Une liste encore en chargement repousserait la zone : elle reste alignée jusqu’à la prochaine action.
  if (!document.querySelector('[aria-busy="true"]')) return;
  const observer = new ResizeObserver(align);
  observer.observe(document.body);
  const actions = new AbortController();
  for (const type of ['wheel', 'touchmove', 'pointerdown', 'keydown', 'focusin']) {
    window.addEventListener(
      type,
      () => {
        observer.disconnect();
        actions.abort();
      },
      { signal: actions.signal, passive: true },
    );
  }
}

/** Lien vers une zone de la page (titre ou champ). */
export function JumpLink({ to, className, children }: { to: string; className?: string; children: ReactNode }) {
  return (
    <a href={`#${to}`} className={className} onClick={(event) => jumpTo(event, to)}>
      {children}
    </a>
  );
}

/** Accès directs aux rubriques d’une page longue. */
export function SectionLinks({ label, items }: { label: string; items: [string, string][] }) {
  return (
    <nav className="section-links" aria-label={label}>
      {items.map(([id, text]) => (
        <JumpLink key={id} to={id}>
          {text}
        </JumpLink>
      ))}
    </nav>
  );
}

/** Pagination d’une liste filtrée par le serveur. */
export function Pager({
  label,
  page,
  size,
  total,
  onChange,
}: {
  label: string;
  page: number;
  size: number;
  total: number;
  onChange: (page: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / size));
  if (pages === 1 && page === 0) return null;
  return (
    <nav className="pagination" aria-label={label}>
      <span>
        Page {page + 1} sur {pages}
      </span>
      <div className="pagination-actions">
        <button
          className="action secondary"
          type="button"
          disabled={page === 0}
          onClick={() => onChange(Math.min(page - 1, pages - 1))}
        >
          Précédente
        </button>
        <button
          className="action secondary"
          type="button"
          disabled={page >= pages - 1}
          onClick={() => onChange(page + 1)}
        >
          Suivante
        </button>
      </div>
    </nav>
  );
}

/** Échec du chargement des choix d’une liste déroulante : sans ce message, la liste paraît simplement vide. */
export function OptionsError({ state, what }: { state: Loadable<unknown>; what: string }) {
  if (!state.error) return null;
  return (
    <div className="error" role="alert">
      <p>
        Chargement impossible : {what}. {state.error.message}
      </p>
      <button type="button" className="action secondary small" onClick={state.reload}>
        Réessayer
      </button>
    </div>
  );
}

export function Loading({ lines = 3 }: { lines?: number }) {
  return (
    <div className="loading" aria-busy="true" aria-live="polite">
      <span className="visually-hidden">Chargement…</span>
      {Array.from({ length: lines }, (_, i) => (
        <div key={i} className={`skeleton ${i === 0 ? 'tall' : ''}`} />
      ))}
    </div>
  );
}

/** Affiche le chargement réservé, l’erreur avec réessai ou le contenu. */
export function DataState<T>({
  state,
  children,
  lines,
}: {
  state: Loadable<T>;
  children: (data: T) => ReactNode;
  lines?: number;
}) {
  if (state.error) {
    return (
      <div className="error" role="alert">
        <p>
          <strong>
            {state.error.status === 404 ? 'Élément introuvable ou non accessible.' : 'Chargement impossible.'}
          </strong>{' '}
          {state.error.status === 404 ? '' : state.error.message}
        </p>
        {state.error.status !== 404 && (
          <button type="button" className="action secondary small" onClick={state.reload}>
            Réessayer
          </button>
        )}
      </div>
    );
  }
  if (state.data === undefined) return <Loading lines={lines} />;
  return <>{children(state.data)}</>;
}

export function Empty({ children, action }: { children: ReactNode; action?: ReactNode }) {
  return (
    <div className="empty">
      <p>{children}</p>
      {action}
    </div>
  );
}

const FIELD_ID = (form: string, field: string) => `${form}-${field}`;

/** Résumé d’erreurs en tête de formulaire (GOV.UK Error Summary) avec lien vers chaque champ. */
export function ErrorSummary({
  error,
  form,
  labels = {},
}: {
  error: ApiError | null;
  form: string;
  labels?: Record<string, string>;
}) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (error) ref.current?.focus();
  }, [error]);
  if (!error) return null;
  const conflict = error.isConflict;
  return (
    <div className="error-summary" role="alert" tabIndex={-1} ref={ref}>
      <h2>
        {conflict
          ? 'Action impossible'
          : error.fieldErrors.length
            ? 'Corrigez les champs suivants'
            : 'Une erreur est survenue'}
      </h2>
      <p>{error.message}</p>
      {error.fieldErrors.length > 0 && (
        <ul>
          {error.fieldErrors.map((f) => (
            <li key={f.field + f.message}>
              <JumpLink className="pill" to={FIELD_ID(form, f.field)}>
                {labels[f.field] ? `${labels[f.field]} : ` : ''}
                {f.message}
              </JumpLink>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function fieldError(error: ApiError | null, field: string): string | undefined {
  return error?.fieldErrors.find((f) => f.field === field)?.message;
}

interface FieldProps {
  form: string;
  name: string;
  label: string;
  error?: ApiError | null;
  hint?: string;
  className?: string;
  children: (props: { id: string; name: string; 'aria-invalid'?: boolean; 'aria-describedby'?: string }) => ReactNode;
}

/** Champ avec libellé visible, aide et message d’erreur lié. */
export function Field({ form, name, label, error, hint, className, children }: FieldProps) {
  const id = FIELD_ID(form, name);
  const message = fieldError(error ?? null, name);
  const describedBy = [hint ? `${id}-hint` : '', message ? `${id}-error` : ''].filter(Boolean).join(' ') || undefined;
  return (
    <div className={`field ${className ?? ''}`}>
      <label htmlFor={id}>{label}</label>
      {hint && (
        <span className="hint" id={`${id}-hint`}>
          {hint}
        </span>
      )}
      {message && (
        <span className="field-error" id={`${id}-error`}>
          {message}
        </span>
      )}
      {children({ id, name, 'aria-invalid': message ? true : undefined, 'aria-describedby': describedBy })}
    </div>
  );
}

/** Modèles Word de l’école (public/modeles), proposés à côté du dépôt correspondant. */
const TEMPLATES = {
  cv: 'cv.docx',
  letter: 'lettre-motivation.docx',
  progress: 'rapport-avancement.docx',
  report: 'rapport-stage.docx',
} as const;

/** Dépôt d’un PDF : type et taille affichés avant l’envoi. */
export function FileField({
  form,
  name,
  label,
  error,
  hint,
  file,
  onChange,
  required,
  template,
}: {
  form: string;
  name: string;
  label: string;
  error?: ApiError | null;
  hint?: string;
  file: File | null;
  onChange: (f: File | null) => void;
  required?: boolean;
  template?: keyof typeof TEMPLATES;
}) {
  return (
    <Field form={form} name={name} label={label} error={error} hint={hint ?? 'PDF uniquement.'}>
      {(p) => (
        <>
          <input
            {...p}
            type="file"
            accept="application/pdf,.pdf"
            required={required}
            onChange={(e) => onChange(e.target.files?.[0] ?? null)}
          />
          {file && (
            <span className="hint" aria-live="polite">
              {file.name} · {fileSize(file.size)}
              {file.type && file.type !== 'application/pdf' ? ' · ce fichier ne semble pas être un PDF' : ''}
            </span>
          )}
          {template && (
            <a className="pill template" href={`/modeles/${TEMPLATES[template]}`} download>
              <FileDown size={16} aria-hidden />
              Modèle Word
              <span className="visually-hidden"> : {label}</span>
            </a>
          )}
        </>
      )}
    </Field>
  );
}

/** Dialogue accessible protégeant une action irréversible : résumé des conséquences et confirmation. */
export function ConfirmDialog({
  open,
  title,
  children,
  confirmLabel,
  danger,
  pending,
  onConfirm,
  onClose,
  error,
}: {
  open: boolean;
  title: string;
  children: ReactNode;
  confirmLabel: string;
  danger?: boolean;
  pending?: boolean;
  onConfirm: () => void;
  onClose: () => void;
  error?: ApiError | null;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const opened = useRef(false);
  const titleId = useId();
  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (open && !d.open) d.showModal?.();
    if (!open && d.open) d.close?.();
    if (open) {
      opened.current = true;
      return;
    }
    // Le bouton d’origine a pu disparaître pendant le dialogue (liste rechargée) : le focus revient alors au contenu.
    const lost = document.activeElement === document.body || d.contains(document.activeElement);
    if (opened.current && lost) {
      document.querySelector<HTMLElement>('main')?.focus({ preventScroll: true });
    }
    opened.current = false;
  }, [open]);
  return (
    <dialog ref={ref} aria-labelledby={titleId} onClose={onClose} onCancel={onClose}>
      <div className="dialog-body">
        <h2 id={titleId}>{title}</h2>
        {error && (
          <p className="error" role="alert">
            {error.message}
          </p>
        )}
        <div>{children}</div>
        <div className="actions">
          <button
            type="button"
            className={`action ${danger ? 'danger-action' : ''}`}
            disabled={pending}
            onClick={onConfirm}
          >
            {pending ? 'Envoi…' : confirmLabel}
          </button>
          <button type="button" className="action secondary" onClick={onClose}>
            Annuler
          </button>
        </div>
      </div>
    </dialog>
  );
}

/** Téléchargement protégé d’un document : pastille avec le format, ou lien simple au sein d’une phrase. */
export function DocLink({
  id,
  children,
  kind = 'PDF',
  inline = false,
  describedBy,
}: {
  id: number | null | undefined;
  children: ReactNode;
  kind?: string;
  inline?: boolean;
  describedBy?: string;
}) {
  if (!id) return null;
  if (inline)
    return (
      <a className="pill" href={`/api/v1/documents/${id}`} download aria-describedby={describedBy}>
        {children}
      </a>
    );
  return (
    <a className="doc-link" href={`/api/v1/documents/${id}`} download aria-describedby={describedBy}>
      <span className="doc-kind" aria-hidden="true">
        {kind}
      </span>
      {children}
    </a>
  );
}

export function Def({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="data">
      {items.map(([k, v]) => (
        <div key={k}>
          <dt>{k}</dt>
          <dd>{v}</dd>
        </div>
      ))}
    </dl>
  );
}
