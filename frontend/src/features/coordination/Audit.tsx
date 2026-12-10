import { useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AuditView, Paged } from '../../api/types';
import { DataState, Empty, PageIntro } from '../../components/ui';
import { dateTime, plural } from '../../lib/format';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

const SIZE = 50;

/** Historique des décisions : auteur, date, motif (F7.5, RG45). */
export function AuditPage() {
  const me = useMe();
  const [params, setParams] = useSearchParams();
  const page = Number(params.get('page') ?? 0) || 0;
  const key = params.toString();
  const state = useLoad(() => api.get<Paged<AuditView>>(`/coordination/audit${query({ yearId: params.get('yearId'), action: params.get('action'), page, size: SIZE })}`), [key]);
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v); else next.delete(k);
    next.delete('page');
    setParams(next);
  };
  return (
    <>
      <PageIntro title="Historique" scope="Espace coordinateur" text="Décisions et changements d’état de vos filières, du plus récent au plus ancien." />
      <form className="filter" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(12rem, 18rem))' }} onSubmit={(e) => { e.preventDefault(); set('action', String(new FormData(e.currentTarget).get('action') ?? '').trim().toUpperCase()); }}>
        <label className="field">Année<select value={params.get('yearId') ?? ''} onChange={(e) => set('yearId', e.target.value)}>
          <option value="">Année courante</option>{me.years.filter((y) => !y.current).map((y) => <option key={y.id} value={y.id}>{y.label}</option>)}</select></label>
        <label className="field">Action (code)<input key={params.get('action')} name="action" defaultValue={params.get('action') ?? ''} placeholder="Ex. CONVENTION_VALIDEE" /></label>
        <div style={{ alignSelf: 'end' }}><button className="action secondary" type="submit">Filtrer</button></div>
      </form>
      <article className="panel">
        <DataState state={state}>
          {(d) => (
            <>
              <h2 role="status">{plural(d.total, 'événement', 'événements')}</h2>
              {d.items.length === 0 ? <Empty>Aucun événement.</Empty> : (
                <div className="table-wrap"><table className="table responsive">
                  <thead><tr><th scope="col">Date</th><th scope="col">Auteur</th><th scope="col">Action</th><th scope="col">Motif et détails</th></tr></thead>
                  <tbody>{d.items.map((a) => (
                    <tr key={a.id}>
                      <td data-label="Date">{dateTime(a.occurredAt)}</td>
                      <td data-label="Auteur">{a.actor ?? 'Système'}</td>
                      <td data-label="Action"><strong>{a.action}</strong><small>{a.entityType}{a.entityId ? ` #${a.entityId}` : ''}{a.program ? ` · ${a.program}` : ''}</small></td>
                      <td data-label="Motif">{a.reason ?? '—'}{a.details && <small>{a.details}</small>}</td>
                    </tr>
                  ))}</tbody>
                </table></div>
              )}
              {d.total > SIZE && (
                <nav className="pagination" aria-label="Pages de l’historique">
                  <span>Page {page + 1} sur {Math.ceil(d.total / SIZE)}</span>
                  <div className="pagination-actions">
                    <button className="action secondary" type="button" disabled={page === 0} onClick={() => { const n = new URLSearchParams(params); n.set('page', String(page - 1)); setParams(n); }}>Précédente</button>
                    <button className="action secondary" type="button" disabled={(page + 1) * SIZE >= d.total} onClick={() => { const n = new URLSearchParams(params); n.set('page', String(page + 1)); setParams(n); }}>Suivante</button>
                  </div>
                </nav>
              )}
            </>
          )}
        </DataState>
      </article>
    </>
  );
}
