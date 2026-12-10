import { type ReactNode, useEffect, useId, useRef } from 'react';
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

export function PageIntro({ title, scope, text, actions, back }: {
  title: string; scope?: string; text?: ReactNode; actions?: ReactNode; back?: { to: string; label: string };
}) {
  useEffect(() => {
    document.title = `${title} · StageENSA`;
  }, [title]);
  return (
    <div className="intro">
      <div>
        {back && <Link className="back" to={back.to}>← {back.label}</Link>}
        <h1>{title}</h1>
        {scope && <p className="scope">{scope}</p>}
        {text && <p>{text}</p>}
      </div>
      {actions && <div className="intro-actions">{actions}</div>}
    </div>
  );
}

export function Loading({ lines = 3 }: { lines?: number }) {
  return (
    <div className="loading" aria-busy="true" aria-live="polite">
      <span className="visually-hidden">Chargement…</span>
      {Array.from({ length: lines }, (_, i) => <div key={i} className={`skeleton ${i === 0 ? 'tall' : ''}`} />)}
    </div>
  );
}

/** Affiche le chargement réservé, l’erreur avec réessai ou le contenu. */
export function DataState<T>({ state, children, lines }: { state: Loadable<T>; children: (data: T) => ReactNode; lines?: number }) {
  if (state.error && state.data === undefined) {
    return (
      <div className="error" role="alert">
        <p><strong>{state.error.status === 404 ? 'Élément introuvable ou non accessible.' : 'Chargement impossible.'}</strong> {state.error.status === 404 ? '' : state.error.message}</p>
        {state.error.status !== 404 && <button type="button" className="action secondary small" onClick={state.reload}>Réessayer</button>}
      </div>
    );
  }
  if (state.data === undefined) return <Loading lines={lines} />;
  return <>{children(state.data)}</>;
}

export function Empty({ children, action }: { children: ReactNode; action?: ReactNode }) {
  return <div className="empty"><p>{children}</p>{action}</div>;
}

const FIELD_ID = (form: string, field: string) => `${form}-${field}`;

/** Résumé d’erreurs en tête de formulaire (GOV.UK Error Summary) avec lien vers chaque champ. */
export function ErrorSummary({ error, form, labels = {} }: { error: ApiError | null; form: string; labels?: Record<string, string> }) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (error) ref.current?.focus();
  }, [error]);
  if (!error) return null;
  const conflict = error.isConflict;
  return (
    <div className="error-summary" role="alert" tabIndex={-1} ref={ref}>
      <h2>{conflict ? 'Action impossible' : error.fieldErrors.length ? 'Corrigez les champs suivants' : 'Une erreur est survenue'}</h2>
      <p>{error.message}</p>
      {error.fieldErrors.length > 0 && (
        <ul>
          {error.fieldErrors.map((f) => (
            <li key={f.field + f.message}><a href={`#${FIELD_ID(form, f.field)}`}>{labels[f.field] ? `${labels[f.field]} : ` : ''}{f.message}</a></li>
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
  form: string; name: string; label: string; error?: ApiError | null; hint?: string; className?: string;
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
      {hint && <span className="hint" id={`${id}-hint`}>{hint}</span>}
      {message && <span className="field-error" id={`${id}-error`}>{message}</span>}
      {children({ id, name, 'aria-invalid': message ? true : undefined, 'aria-describedby': describedBy })}
    </div>
  );
}

/** Dépôt d’un PDF : type et taille affichés avant l’envoi. */
export function FileField({ form, name, label, error, hint, file, onChange, required }: {
  form: string; name: string; label: string; error?: ApiError | null; hint?: string; file: File | null;
  onChange: (f: File | null) => void; required?: boolean;
}) {
  return (
    <Field form={form} name={name} label={label} error={error} hint={hint ?? 'PDF uniquement.'}>
      {(p) => (
        <>
          <input {...p} type="file" accept="application/pdf,.pdf" required={required}
            onChange={(e) => onChange(e.target.files?.[0] ?? null)} />
          {file && <span className="hint" aria-live="polite">{file.name} · {fileSize(file.size)}{file.type && file.type !== 'application/pdf' ? ' · ce fichier ne semble pas être un PDF' : ''}</span>}
        </>
      )}
    </Field>
  );
}

/** Dialogue accessible protégeant une action irréversible : résumé des conséquences et confirmation. */
export function ConfirmDialog({ open, title, children, confirmLabel, danger, pending, onConfirm, onClose, error }: {
  open: boolean; title: string; children: ReactNode; confirmLabel: string; danger?: boolean; pending?: boolean;
  onConfirm: () => void; onClose: () => void; error?: ApiError | null;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (open && !d.open) d.showModal?.();
    if (!open && d.open) d.close?.();
  }, [open]);
  return (
    <dialog ref={ref} aria-labelledby={titleId} onClose={onClose} onCancel={onClose}>
      <div className="dialog-body">
        <h2 id={titleId}>{title}</h2>
        {error && <p className="error" role="alert">{error.message}</p>}
        <div>{children}</div>
        <div className="actions">
          <button type="button" className={`action ${danger ? 'danger-action' : ''}`} disabled={pending} onClick={onConfirm}>
            {pending ? 'Envoi…' : confirmLabel}
          </button>
          <button type="button" className="action secondary" onClick={onClose}>Annuler</button>
        </div>
      </div>
    </dialog>
  );
}

/** Téléchargement protégé d’un document : pastille avec le format, ou lien simple au sein d’une phrase. */
export function DocLink({ id, children, kind = 'PDF', inline = false }: {
  id: number | null | undefined; children: ReactNode; kind?: string; inline?: boolean;
}) {
  if (!id) return null;
  if (inline) return <a href={`/api/v1/documents/${id}`} download>{children}</a>;
  return <a className="doc-link" href={`/api/v1/documents/${id}`} download><span className="doc-kind" aria-hidden="true">{kind}</span>{children}</a>;
}

export function Def({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="data">
      {items.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}
    </dl>
  );
}
