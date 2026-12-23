import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { DefenseMissing, DefenseReadiness, DefenseRow } from '../../api/types';
import { Badge, DataState, Empty, PageIntro, Tag } from '../../components/ui';
import { civilShort, grade, interval, plural } from '../../lib/format';
import { JURY_ROLES, MENTIONS } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';
import { ProgramSelect, useSelectedProgram } from '../../components/ProgramSelect';
import { YearSelect, useEffectiveYear } from '../../components/YearSelect';

const MISSING: Record<DefenseMissing, string> = {
  ENCADRANT: 'Encadrant à affecter',
  JURY: 'Jury à constituer',
  RAPPORT_FINAL: 'Rapport final attendu',
};
const FILTERS: [DefenseReadiness, string][] = [
  ['PRETE', 'Prêtes à planifier'],
  ['PREREQUIS_MANQUANT', 'Prérequis manquants'],
  ['PLANIFIEE', 'Planifiées'],
];

/** Action du coordinateur selon l’état de préparation calculé par le serveur (même règle que la planification). */
function CoordinatorAction({ r, archived }: { r: DefenseRow; archived: boolean }) {
  const { search } = useLocation();
  if (r.finalGrade != null)
    return (
      <>
        {grade(r.finalGrade)} · {MENTIONS[r.mention ?? '']}
      </>
    );
  if (archived)
    return r.defenseId ? (
      <Link
        aria-describedby={`pfe-${r.agreementId}`}
        className="action secondary small"
        to={`/soutenances/${r.defenseId}${search}`}
      >
        Consulter
      </Link>
    ) : (
      <>—</>
    );
  if (r.readiness === 'PLANIFIEE')
    return (
      <Link
        aria-describedby={`pfe-${r.agreementId}`}
        className="action secondary small"
        to={`/soutenances/${r.defenseId}${search}`}
      >
        Ouvrir
      </Link>
    );
  if (r.readiness === 'PRETE')
    return (
      <Link
        aria-describedby={`pfe-${r.agreementId}`}
        className="action small"
        to={`/soutenances/${r.defenseId}${search}`}
      >
        Planifier
      </Link>
    );
  if (r.missing.includes('ENCADRANT'))
    return (
      <Link
        aria-describedby={`pfe-${r.agreementId}`}
        className="action secondary small"
        to={`/dossiers/${r.agreementId}`}
        state={{ back: { to: `/coordination/soutenances${search}`, label: 'Soutenances' } }}
      >
        Affecter un encadrant
      </Link>
    );
  if (r.missing.includes('JURY'))
    return (
      <Link
        aria-describedby={`pfe-${r.agreementId}`}
        className="action secondary small"
        to={`/coordination/soutenances/jury/${r.agreementId}${search}`}
      >
        Constituer le jury
      </Link>
    );
  return <span className="muted">En attente du rapport final</span>;
}

/** PFE signés et leur soutenance : la coordination planifie, l’enseignant retrouve ses jurys. */
export function DefenseListPage() {
  const me = useMe();
  const { search } = useLocation();
  const program = useSelectedProgram();
  const coordinator = me.role === 'COORDINATEUR';
  const [params, setParams] = useSearchParams();
  const yearId = params.get('yearId') ?? '';
  const filter = (params.get('etat') ?? '') as DefenseReadiness | '';
  const year = useEffectiveYear(yearId);
  const yearInfo = me.years.find((y) => String(y.id) === year);
  const archived = yearInfo?.status === 'ARCHIVED';
  const label = yearInfo?.label ?? me.currentYear?.label ?? '';
  const programId = program ? String(program.id) : '';
  const state = useLoad(
    () => api.get<DefenseRow[]>(`/defenses${query({ yearId: year, programId })}`),
    [year, programId],
  );
  const update = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v);
    else next.delete(k);
    setParams(next);
  };
  return (
    <>
      <PageIntro
        title={coordinator ? 'Soutenances' : 'Mes jurys'}
        text={
          coordinator
            ? 'Constituez les jurys, planifiez sans double réservation et validez les procès-verbaux.'
            : 'Vous pouvez modifier vos notes jusqu’à la validation du procès-verbal.'
        }
      />
      <div className="list-filters">
        <YearSelect value={yearId} onChange={(v) => update('yearId', v)} />
        <ProgramSelect />
      </div>
      {archived && (
        <p className="warning">
          Année {label} archivée : consultation seule. Les jurys, créneaux et notes ne sont plus modifiables.
        </p>
      )}
      <DataState state={state}>
        {(rows) => {
          const list = rows.filter((r) => coordinator || r.juryRole);
          const counts = Object.fromEntries(
            FILTERS.map(([k]) => [k, list.filter((r) => r.readiness === k).length]),
          ) as Record<DefenseReadiness, number>;
          const shown = coordinator && filter ? list.filter((r) => r.readiness === filter) : list;
          const reportMissing = list.filter((r) => r.missing.includes('RAPPORT_FINAL')).length;
          return (
            <article className="panel">
              <h2>{plural(list.length, 'PFE signé', 'PFE signés')}</h2>
              {coordinator && list.length > 0 && (
                <>
                  <dl className="readiness">
                    <div>
                      <dt>Prêtes à planifier</dt>
                      <dd>{counts.PRETE}</dd>
                    </div>
                    <div>
                      <dt>Prérequis manquants</dt>
                      <dd>{counts.PREREQUIS_MANQUANT}</dd>
                      {reportMissing > 0 && (
                        <dd className="metric-note">
                          dont {plural(reportMissing, 'rapport final attendu', 'rapports finaux attendus')}
                        </dd>
                      )}
                    </div>
                    <div>
                      <dt>Planifiées</dt>
                      <dd>{counts.PLANIFIEE}</dd>
                    </div>
                  </dl>
                  <div className="segmented" role="group" aria-label="Filtrer par état de préparation">
                    <button type="button" aria-pressed={!filter} onClick={() => update('etat', '')}>
                      Toutes ({list.length})
                    </button>
                    {FILTERS.map(([k, l]) => (
                      <button key={k} type="button" aria-pressed={filter === k} onClick={() => update('etat', k)}>
                        {l} ({counts[k]})
                      </button>
                    ))}
                  </div>
                  <p className="visually-hidden" role="status">
                    {filter ? `${plural(shown.length, 'dossier affiché', 'dossiers affichés')}` : ''}
                  </p>
                </>
              )}
              {list.length === 0 ? (
                <Empty>
                  {coordinator
                    ? 'Aucun PFE signé pour cette année.'
                    : 'Aucun jury ne vous est attribué pour le moment.'}
                </Empty>
              ) : shown.length === 0 ? (
                <Empty
                  action={
                    <button type="button" className="action secondary" onClick={() => update('etat', '')}>
                      Afficher tous les PFE
                    </button>
                  }
                >
                  Aucun dossier dans cet état.
                </Empty>
              ) : (
                <div className="table-wrap">
                  <table className="table responsive">
                    <thead>
                      <tr>
                        <th scope="col">Étudiant</th>
                        <th scope="col">État</th>
                        <th scope="col">Créneau</th>
                        <th scope="col">Préparation</th>
                        <th scope="col">{coordinator ? 'Action ou résultat' : 'Ma note'}</th>
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((r) => (
                        <tr key={r.agreementId}>
                          <td>
                            <strong id={`pfe-${r.agreementId}`}>
                              {r.defenseId ? (
                                <Link to={`/soutenances/${r.defenseId}${search}`}>{r.studentName}</Link>
                              ) : (
                                r.studentName
                              )}
                            </strong>
                            <small>
                              {r.reference} · {r.companyName}
                            </small>
                            {r.juryRole && <small>Mon rôle : {JURY_ROLES[r.juryRole]}</small>}
                          </td>
                          <td data-label="État">
                            {r.status ? <Badge kind="DEF" value={r.status} /> : <Tag tone="inactive">Sans jury</Tag>}
                          </td>
                          <td data-label="Créneau">
                            {r.startsAt ? (
                              <>
                                {interval(r.startsAt, r.endsAt)}
                                <small>Salle {r.roomCode}</small>
                              </>
                            ) : (
                              '—'
                            )}
                          </td>
                          <td data-label="Préparation">
                            {r.readiness === 'PLANIFIEE' ? (
                              <Tag>Créneau réservé</Tag>
                            ) : r.readiness === 'PRETE' ? (
                              <Tag>Prête à planifier</Tag>
                            ) : (
                              <ul className="missing">
                                {r.missing.map((m) => (
                                  <li key={m}>
                                    <Tag tone="wait">{MISSING[m]}</Tag>
                                  </li>
                                ))}
                              </ul>
                            )}
                            <small>
                              Fin de stage {civilShort(r.endDate)} ·{' '}
                              {r.tutorEvaluated ? 'tuteur : évalué' : 'tuteur : évaluation attendue'}
                            </small>
                          </td>
                          <td data-label={coordinator ? 'Action ou résultat' : 'Ma note'}>
                            {coordinator ? (
                              <CoordinatorAction r={r} archived={archived} />
                            ) : r.myGrade != null ? (
                              `${grade(r.myGrade)} / 20`
                            ) : r.defenseId && !archived ? (
                              <Link
                                className="action secondary small"
                                aria-describedby={`pfe-${r.agreementId}`}
                                to={`/soutenances/${r.defenseId}${search}`}
                              >
                                Saisir ma note
                              </Link>
                            ) : (
                              '—'
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </article>
          );
        }}
      </DataState>
    </>
  );
}
