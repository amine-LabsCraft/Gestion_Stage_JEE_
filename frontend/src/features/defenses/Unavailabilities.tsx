import { type FormEvent, useState } from 'react';
import { api } from '../../api/client';
import type { Booking } from '../../api/types';
import { DataState, Empty, ErrorSummary, Field, PageIntro } from '../../components/ui';
import { casablancaToIso, hour, interval } from '../../lib/format';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';

export function UnavailabilitiesPage() {
  const state = useLoad(() => api.get<Booking[]>('/me/unavailabilities'), []);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [v, setV] = useState({ start: '', end: '', reason: '' });
  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    void submit.run(() => api.post('/me/unavailabilities', { startsAt: casablancaToIso(v.start), endsAt: casablancaToIso(v.end), reason: v.reason || null }),
      () => { announce('Indisponibilité enregistrée.'); setV({ start: '', end: '', reason: '' }); state.reload(); });
  };
  return (
    <>
      <PageIntro title="Mes indisponibilités" scope="Espace enseignant" text="La coordination ne peut pas vous placer dans un jury sur ces périodes." />
      <div className="split">
        <article className="panel">
          <h2>Périodes déclarées</h2>
          <DataState state={state}>
            {(rows) => rows.length === 0 ? <Empty>Aucune indisponibilité déclarée.</Empty> : rows.map((b) => (
              <div className="item item-head" key={b.resourceId + b.startsAt}>
                <span>{interval(b.startsAt, b.endsAt)}{b.reason ? ` · ${b.reason}` : ''}</span>
                <button type="button" className="action secondary small" aria-label={`Supprimer l’indisponibilité du ${interval(b.startsAt, b.endsAt)}`}
                  onClick={() => void submit.run(() => api.del(`/me/unavailabilities/${b.resourceId}`), () => { announce('Indisponibilité supprimée.'); state.reload(); })}>Supprimer</button>
              </div>
            ))}
          </DataState>
        </article>
        <form className="panel" onSubmit={onSubmit} noValidate>
          <h2>Déclarer une période</h2>
          <ErrorSummary error={submit.error} form="unav" labels={{ startsAt: 'Début', endsAt: 'Fin' }} />
          <Field form="unav" name="startsAt" label="Début (Casablanca)" error={submit.error}>{(p) => <input {...p} type="datetime-local" value={v.start} onChange={(e) => setV({ ...v, start: e.target.value })} />}</Field>
          <Field form="unav" name="endsAt" label="Fin (Casablanca)" error={submit.error}>{(p) => <input {...p} type="datetime-local" value={v.end} onChange={(e) => setV({ ...v, end: e.target.value })} />}</Field>
          <Field form="unav" name="reason" label="Motif (facultatif)" error={submit.error}>{(p) => <input {...p} maxLength={200} value={v.reason} onChange={(e) => setV({ ...v, reason: e.target.value })} />}</Field>
          {v.start && v.end && <p className="muted">De {hour(casablancaToIso(v.start))} à {hour(casablancaToIso(v.end))}</p>}
          <div className="actions"><button className="action" type="submit" disabled={!v.start || !v.end || submit.pending}>Enregistrer</button></div>
        </form>
      </div>
    </>
  );
}
