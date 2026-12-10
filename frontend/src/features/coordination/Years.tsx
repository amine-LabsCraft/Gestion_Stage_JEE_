import { useEffect, useState } from 'react';
import { api } from '../../api/client';
import type { ParameterView, YearView } from '../../api/types';
import { ConfirmDialog, DataState, ErrorSummary, PageIntro, Tag } from '../../components/ui';
import { dateOf } from '../../lib/format';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { useSession } from '../../session/session';

/** Années universitaires, paramètres versionnés (RG46), ouverture et archivage (RG48). */
export function YearsPage() {
  const { refresh } = useSession();
  const years = useLoad(() => api.get<YearView[]>('/coordination/years'), []);
  const [selected, setSelected] = useState<number | null>(null);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [dialog, setDialog] = useState<'open' | YearView | null>(null);
  useEffect(() => {
    if (years.data && selected == null) setSelected(years.data.find((y) => y.current)?.id ?? years.data[0]?.id ?? null);
  }, [years.data, selected]);

  return (
    <>
      <PageIntro title="Années et paramètres" scope="Espace coordinateur" text="Les paramètres s’appliquent à l’année choisie ; chaque modification crée une nouvelle version."
        actions={<button type="button" className="action secondary" onClick={() => setDialog('open')}>Ouvrir l’année suivante</button>} />
      <div className="split">
        <div>{selected != null && years.data && <Parameters key={selected} year={years.data.find((y) => y.id === selected)!} />}</div>
        <article className="panel">
          <h2>Années universitaires</h2>
          {submit.error && !dialog && <p className="error" role="alert">{submit.error.message}</p>}
          <DataState state={years}>
            {(rows) => rows.map((y) => (
              <div className="item" key={y.id}>
                <div className="item-head">
                  <h3>{y.label}</h3>
                  <span>{y.current && <Tag>Courante</Tag>} {y.status === 'ARCHIVED' && <Tag tone="inactive">Archivée</Tag>}</span>
                </div>
                <div className="actions" style={{ marginTop: '.4rem' }}>
                  <button type="button" className="action secondary small" aria-pressed={selected === y.id} onClick={() => setSelected(y.id)}>Paramètres</button>
                  {y.status !== 'ARCHIVED' && !y.current && <button type="button" className="action secondary small" onClick={() => setDialog(y)}>Archiver</button>}
                </div>
              </div>
            ))}
          </DataState>
        </article>
      </div>
      <ConfirmDialog open={dialog === 'open'} title="Ouvrir l’année suivante" confirmLabel="Ouvrir l’année" pending={submit.pending} error={submit.error} onClose={() => setDialog(null)}
        onConfirm={() => void submit.run(() => api.post('/coordination/years'), async () => { setDialog(null); announce('Nouvelle année ouverte.'); years.reload(); await refresh(); })}>
        <p>La nouvelle année devient courante. Les paramètres sont recopiés et les étudiants actifs non diplômés sont réinscrits au niveau supérieur.</p>
      </ConfirmDialog>
      <ConfirmDialog open={typeof dialog === 'object' && dialog != null} title="Archiver l’année" confirmLabel="Archiver" danger pending={submit.pending} error={submit.error} onClose={() => setDialog(null)}
        onConfirm={() => typeof dialog === 'object' && dialog && void submit.run(() => api.post(`/coordination/years/${dialog.id}/archive`), async () => { setDialog(null); announce('Année archivée.'); years.reload(); await refresh(); })}>
        <p>L’année {typeof dialog === 'object' && dialog ? dialog.label : ''} passera en lecture seule : plus aucune modification, y compris par les tâches automatiques. Consultation et exports restent possibles. Cette action est définitive.</p>
      </ConfirmDialog>
    </>
  );
}

function Parameters({ year }: { year: YearView }) {
  const state = useLoad(() => api.get<ParameterView[]>(`/coordination/years/${year.id}/parameters`), [year.id]);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [values, setValues] = useState<Record<string, string>>({});
  const archived = year.status === 'ARCHIVED';
  return (
    <form className="panel" noValidate onSubmit={(e) => { e.preventDefault();
      const changed = Object.fromEntries(Object.entries(values).map(([k, v]) => [k, Number(v)]));
      void submit.run(() => api.put(`/coordination/years/${year.id}/parameters`, { values: changed }), () => { announce('Paramètres enregistrés.'); setValues({}); state.reload(); }); }}>
      <h2>Paramètres {year.label}</h2>
      {archived && <p className="warning">Année archivée : paramètres en lecture seule.</p>}
      <ErrorSummary error={submit.error} form="params" />
      <DataState state={state}>
        {(rows) => (
          <div className="table-wrap"><table className="table">
            <thead><tr><th scope="col">Paramètre</th><th scope="col">Valeur</th><th scope="col">Version</th></tr></thead>
            <tbody>{rows.map((p) => (
              <tr key={p.key}>
                <td><label htmlFor={`param-${p.key}`}>{p.label}</label><small>De {p.min} à {p.max}</small></td>
                <td><input id={`param-${p.key}`} className="grade-input" type="number" min={p.min} max={p.max} disabled={archived}
                  style={{ minBlockSize: 44, padding: '.4rem', border: '1px solid #899b94', borderRadius: 4, background: 'var(--papier)' }}
                  value={values[p.key] ?? String(p.value)} onChange={(e) => setValues({ ...values, [p.key]: e.target.value })} /></td>
                <td>v{p.version}<small>{p.changedAt ? `${dateOf(p.changedAt)}${p.changedBy ? ` · ${p.changedBy}` : ''}` : 'Valeur initiale'}</small></td>
              </tr>
            ))}</tbody>
          </table></div>
        )}
      </DataState>
      {!archived && <div className="actions"><button className="action" type="submit" disabled={submit.pending || Object.keys(values).length === 0}>Enregistrer les paramètres</button></div>}
    </form>
  );
}
