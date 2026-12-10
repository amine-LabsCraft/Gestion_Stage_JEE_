import { Link, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AgreementRow } from '../../api/types';
import { Badge, DataState, Empty, PageIntro } from '../../components/ui';
import { civilShort, plural } from '../../lib/format';
import { OFFER_TYPES, status } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { YearSelect, useEffectiveYear } from '../../components/YearSelect';

const STATUSES = ['BROUILLON', 'A_VALIDER', 'VALIDEE', 'SIGNEE', 'REFUSEE', 'ANNULEE'];

/** Liste des dossiers accessibles (entreprise, encadrant, coordination) ; filtres conservés dans l’URL. */
export function AgreementListPage({ title, scope, text }: { title: string; scope: string; text: string }) {
  const [params, setParams] = useSearchParams();
  const yearId = params.get('yearId') ?? '';
  const year = useEffectiveYear(yearId);
  const st = params.get('status') ?? '';
  const state = useLoad(() => api.get<AgreementRow[]>(`/agreements${query({ yearId: year, status: st })}`), [year, st]);
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v); else next.delete(k);
    setParams(next);
  };
  return (
    <>
      <PageIntro title={title} scope={scope} text={text} />
      <div className="filter" style={{ gridTemplateColumns: 'repeat(auto-fit, minmax(12rem, 16rem))' }}>
        <label className="field">État
          <select value={st} onChange={(e) => set('status', e.target.value)}>
            <option value="">Tous les états</option>
            {STATUSES.map((s) => <option key={s} value={s}>{status('AGR', s).label}</option>)}
          </select>
        </label>
        <YearSelect value={yearId} onChange={(v) => set('yearId', v)} />
      </div>
      <article className="panel">
        <DataState state={state}>
          {(rows) => (
            <>
              <h2 role="status">{plural(rows.length, 'dossier', 'dossiers')}</h2>
              {rows.length === 0 ? <Empty>{st ? 'Aucun dossier dans cet état.' : 'Aucun dossier pour cette année.'}</Empty> : (
                <div className="table-wrap">
                  <table className="table responsive">
                    <thead><tr><th scope="col">Dossier</th><th scope="col">Entreprise</th><th scope="col">Période</th><th scope="col">Encadrement</th><th scope="col">État</th></tr></thead>
                    <tbody>
                      {rows.map((g) => (
                        <tr key={g.id}>
                          <td><strong><Link to={`/dossiers/${g.id}`}>{g.studentName}</Link></strong><small>{g.reference ?? 'Sans numéro'} · {OFFER_TYPES[g.offerType]} · {g.programCode}</small></td>
                          <td data-label="Entreprise">{g.companyName}<small>{g.subject ?? 'Sujet à renseigner'}</small></td>
                          <td data-label="Période">{civilShort(g.startDate)} – {civilShort(g.endDate)}</td>
                          <td data-label="Encadrement">{g.supervisorName ?? <span className="badge wait">Encadrant à affecter</span>}<small>Tuteur : {g.tutorName ?? '—'}</small></td>
                          <td data-label="État"><Badge kind="AGR" value={g.status} />{g.defenseStatus && <small><Badge kind="DEF" value={g.defenseStatus} /></small>}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </>
          )}
        </DataState>
      </article>
    </>
  );
}
