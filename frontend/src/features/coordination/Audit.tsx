import { useRef } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AuditView, Paged } from '../../api/types';
import { DataState, Empty, PageIntro, Pager } from '../../components/ui';
import { dateTime, plural } from '../../lib/format';
import { AUDIT_ACTIONS } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

const SIZES = [10, 25, 50];

/** Historique des décisions : auteur, date, motif (F7.5, RG45). */
export function AuditPage() {
  const me = useMe();
  const [params, setParams] = useSearchParams();
  const results = useRef<HTMLElement>(null);
  const requestedPage = Number(params.get('page'));
  const page = Number.isSafeInteger(requestedPage) && requestedPage > 0 ? requestedPage : 0;
  // Les anciens liens de pagination utilisaient implicitement 50 lignes.
  const size = SIZES.find((s) => s === Number(params.get('size'))) ?? (params.has('page') ? 50 : 10);
  const changePage = (index: number) => {
    const next = new URLSearchParams(params);
    next.set('page', String(index));
    next.set('size', String(size));
    setParams(next);
    results.current?.focus();
    results.current?.scrollIntoView({ block: 'start' });
  };
  const key = params.toString();
  const state = useLoad(
    () =>
      api.get<Paged<AuditView>>(
        `/coordination/audit${query({ yearId: params.get('yearId'), action: params.get('action'), page, size })}`,
      ),
    [key],
  );
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v);
    else next.delete(k);
    next.delete('page');
    if (k !== 'size') next.set('size', String(size));
    setParams(next);
  };
  return (
    <>
      <PageIntro
        title="Historique"
        scope="Espace coordinateur"
        text="Décisions et changements d’état de vos filières, du plus récent au plus ancien."
      />
      <form
        className="filter"
        style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(12rem, 18rem))' }}
        onSubmit={(e) => {
          e.preventDefault();
          set(
            'action',
            String(new FormData(e.currentTarget).get('action') ?? '')
              .trim()
              .toUpperCase(),
          );
        }}
      >
        <label className="field">
          Année
          <select value={params.get('yearId') ?? ''} onChange={(e) => set('yearId', e.target.value)}>
            <option value="">Année courante</option>
            {me.years
              .filter((y) => !y.current)
              .map((y) => (
                <option key={y.id} value={y.id}>
                  {y.label}
                </option>
              ))}
          </select>
        </label>
        <label className="field">
          Action (code)
          <input
            key={params.get('action')}
            name="action"
            defaultValue={params.get('action') ?? ''}
            placeholder="Ex. CONVENTION_VALIDEE"
            list="codes-historique"
          />
          <datalist id="codes-historique">
            {Object.entries(AUDIT_ACTIONS).map(([code, label]) => (
              <option key={code} value={code}>
                {label}
              </option>
            ))}
          </datalist>
        </label>
        <label className="field">
          Événements par page
          <select value={size} onChange={(e) => set('size', e.target.value)}>
            {SIZES.map((count) => (
              <option key={count} value={count}>
                {count}
              </option>
            ))}
          </select>
        </label>
        <div style={{ alignSelf: 'end' }}>
          <button className="action secondary" type="submit">
            Filtrer
          </button>
        </div>
      </form>
      <article className="panel" ref={results} aria-label="Résultats de l’historique" tabIndex={-1}>
        <DataState state={state}>
          {(d) => (
            <>
              <h2 role="status">{plural(d.total, 'événement', 'événements')}</h2>
              {d.items.length === 0 ? (
                <Empty
                  action={
                    params.get('action') ? (
                      <button type="button" className="action secondary" onClick={() => set('action', '')}>
                        Afficher toutes les actions
                      </button>
                    ) : undefined
                  }
                >
                  {params.get('action')
                    ? `Aucun événement « ${params.get('action')} » pour cette année.`
                    : 'Aucun événement pour cette année.'}
                </Empty>
              ) : (
                <div className="table-wrap">
                  <table className="table responsive">
                    <thead>
                      <tr>
                        <th scope="col">Date</th>
                        <th scope="col">Auteur</th>
                        <th scope="col">Action</th>
                        <th scope="col">Motif et détails</th>
                      </tr>
                    </thead>
                    <tbody>
                      {d.items.map((a) => (
                        <tr key={a.id}>
                          <td data-label="Date">{dateTime(a.occurredAt)}</td>
                          <td data-label="Auteur">{a.actor ?? 'Système'}</td>
                          <td data-label="Action">
                            <strong>{AUDIT_ACTIONS[a.action] ?? a.action}</strong>
                            <small>
                              {AUDIT_ACTIONS[a.action] && `${a.action} · `}
                              {a.entityType}
                              {a.entityId ? ` #${a.entityId}` : ''}
                              {a.program ? ` · ${a.program}` : ''}
                            </small>
                          </td>
                          <td data-label="Motif">
                            {a.reason ?? '—'}
                            {a.details && <small>{a.details}</small>}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              <Pager label="Pages de l’historique" page={page} size={size} total={d.total} onChange={changePage} />
            </>
          )}
        </DataState>
      </article>
    </>
  );
}
