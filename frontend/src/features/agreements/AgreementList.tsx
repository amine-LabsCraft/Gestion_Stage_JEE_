import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AgreementRow } from '../../api/types';
import { Badge, DataState, Empty, PageIntro } from '../../components/ui';
import { civilShort, plural } from '../../lib/format';
import { OFFER_TYPES, status } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { matches } from '../../lib/search';
import { ProgramSelect, useSelectedProgram } from '../../components/ProgramSelect';
import { YearSelect, useEffectiveYear } from '../../components/YearSelect';

const STATUSES = ['BROUILLON', 'A_VALIDER', 'VALIDEE', 'SIGNEE', 'REFUSEE', 'ANNULEE'];

/** Liste des dossiers accessibles (entreprise, encadrant, coordination) ; filtres conservés dans l’URL. */
export function AgreementListPage({ title, text }: { title: string; text: string }) {
  const [params, setParams] = useSearchParams();
  const program = useSelectedProgram();
  const location = useLocation();
  const yearId = params.get('yearId') ?? '';
  const year = useEffectiveYear(yearId);
  const search = params.get('q') ?? '';
  const term = search.trim();
  const st = params.get('status') ?? '';
  // Année, filière et état filtrés par le serveur sur la liste complète autorisée (plus de plafond à 500).
  const programId = program ? String(program.id) : '';
  const state = useLoad(
    () => api.get<AgreementRow[]>(`/agreements${query({ yearId: year, programId, status: st })}`),
    [year, programId, st],
  );
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v);
    else next.delete(k);
    setParams(next, { replace: k === 'q' });
  };
  const clear = () => {
    const next = new URLSearchParams(params);
    next.delete('q');
    next.delete('status');
    setParams(next);
  };
  return (
    <>
      <PageIntro title={title} text={text} />
      <div className="list-filters">
        <label className="field">
          Rechercher un dossier
          <input
            type="search"
            placeholder="Étudiant, entreprise ou référence"
            value={search}
            onChange={(event) => set('q', event.target.value)}
          />
        </label>
        <label className="field">
          État
          <select value={st} onChange={(e) => set('status', e.target.value)}>
            <option value="">Tous les états</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {status('AGR', s).label}
              </option>
            ))}
          </select>
        </label>
        <YearSelect value={yearId} onChange={(v) => set('yearId', v)} />
        <ProgramSelect />
      </div>
      <article className="panel">
        <DataState state={state}>
          {(data) => {
            const rows = data.filter((row) =>
              matches([row.studentName, row.companyName, row.reference, row.studentNumber], search),
            );
            return (
              <>
                <h2 role="status">{plural(rows.length, 'dossier', 'dossiers')}</h2>
                {rows.length === 0 ? (
                  <Empty
                    action={
                      term || st ? (
                        <button className="action secondary" type="button" onClick={clear}>
                          {st ? 'Effacer les critères' : 'Effacer la recherche'}
                        </button>
                      ) : undefined
                    }
                  >
                    {term || st
                      ? 'Aucun dossier ne correspond à ces critères.'
                      : `Aucune convention pour cette année${program ? ` en ${program.code}` : ''}. Un dossier apparaît ici après la confirmation d’un stage par l’étudiant.`}
                  </Empty>
                ) : (
                  <div className="table-wrap">
                    <table className="table responsive compact">
                      <thead>
                        <tr>
                          <th scope="col">Dossier</th>
                          <th scope="col">État</th>
                          <th scope="col">Entreprise</th>
                          <th scope="col">Période</th>
                          <th scope="col">Encadrement</th>
                        </tr>
                      </thead>
                      <tbody>
                        {rows.map((g) => (
                          <tr key={g.id}>
                            <td>
                              <strong>
                                <Link
                                  to={`/dossiers/${g.id}`}
                                  state={{ back: { to: location.pathname + location.search, label: title } }}
                                >
                                  {g.studentName}
                                </Link>
                              </strong>
                              <small>
                                {g.reference ?? 'Sans numéro'} · {OFFER_TYPES[g.offerType]} · {g.programCode}
                              </small>
                            </td>
                            <td data-label="État">
                              <Badge kind="AGR" value={g.status} />
                              {g.defenseStatus && (
                                <small>
                                  <Badge kind="DEF" value={g.defenseStatus} />
                                </small>
                              )}
                            </td>
                            <td data-label="Entreprise">
                              {g.companyName}
                              <small>{g.subject ?? 'Sujet à renseigner'}</small>
                            </td>
                            <td data-label="Période">
                              {civilShort(g.startDate)} – {civilShort(g.endDate)}
                            </td>
                            <td data-label="Encadrement">
                              {g.supervisorName ?? <span className="badge wait">Encadrant à affecter</span>}
                              <small>Tuteur : {g.tutorName ?? '—'}</small>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </>
            );
          }}
        </DataState>
      </article>
    </>
  );
}
