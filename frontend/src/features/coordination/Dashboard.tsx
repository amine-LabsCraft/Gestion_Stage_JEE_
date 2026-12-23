import { Link, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { CoordinatorDashboard } from '../../api/types';
import { ProgramSelect } from '../../components/ProgramSelect';
import { DataState, Empty, PageIntro, SectionLinks } from '../../components/ui';
import { dateOf, percent, plural } from '../../lib/format';
import { status } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

const EXPORTS: [string, string][] = [
  ['students-without-internship', 'Étudiants sans stage'],
  ['agreements', 'Conventions'],
  ['defenses', 'Soutenances et résultats'],
];

/** Barres avec équivalent textuel (valeurs écrites et tableau) pour les lecteurs d’écran. */
function Bars({
  title,
  rows,
  unit = '',
}: {
  title: string;
  rows: { label: string; value: number; max: number; text: string; over?: boolean }[];
  unit?: string;
}) {
  return (
    <figure>
      <figcaption className="visually-hidden">
        {title}
        {unit}
      </figcaption>
      <ul className="bars">
        {rows.map((r) => (
          <li key={r.label}>
            <span title={r.label}>{r.label}</span>
            <span className={`track ${r.over ? 'over' : ''}`} aria-hidden="true">
              <i style={{ width: `${r.max ? Math.min(100, (r.value / r.max) * 100) : 0}%` }} />
            </span>
            <strong>{r.text}</strong>
          </li>
        ))}
      </ul>
    </figure>
  );
}

export function CoordinatorDashboardPage() {
  const me = useMe();
  const [params, setParams] = useSearchParams();
  const yearId = params.get('yearId') ?? '';
  const programId = params.get('programId') ?? '';
  const state = useLoad(
    () => api.get<CoordinatorDashboard>(`/coordination/dashboard${query({ yearId, programId })}`),
    [yearId, programId],
  );
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v);
    else next.delete(k);
    setParams(next);
  };
  const ctx = query({ yearId, programId });
  return (
    <>
      <PageIntro
        title="Pilotage des stages"
        actions={
          <>
            <label className="field">
              Année universitaire
              <select value={yearId} onChange={(e) => set('yearId', e.target.value)}>
                {me.years.map((y) => (
                  <option key={y.id} value={y.current ? '' : y.id}>
                    {y.label}
                    {y.status === 'ARCHIVED' ? ' · archivée' : y.current ? ' · courante' : ''}
                  </option>
                ))}
              </select>
            </label>
            <ProgramSelect />
          </>
        }
      />
      <DataState state={state}>
        {(d) => {
          const placedTotal = d.placement.reduce((a, p) => a + p.placed, 0);
          const studentsTotal = d.placement.reduce((a, p) => a + p.students, 0);
          const maxSector = Math.max(1, ...d.sectors.map((s) => s.count));
          const maxCity = Math.max(1, ...d.cities.map((s) => s.count));
          const pending = d.pendingOffers + d.pendingCompanies + d.pendingAgreementsCount;
          return (
            <>
              <SectionLinks
                label="Rubriques du pilotage"
                items={[
                  ['placement', 'Placement'],
                  ['encadrants', 'Encadrants'],
                  ['exports', 'Exports CSV'],
                ]}
              />
              {d.archived && (
                <div className="warning archived-note" role="status">
                  <p>
                    <strong>Année {d.yearLabel} archivée, en lecture seule.</strong> Les chiffres, les listes et les
                    exports restent consultables.
                  </p>
                  <p className="actions">
                    <Link className="action secondary small" to={`/coordination/conventions${ctx}`}>
                      Consulter les conventions
                    </Link>
                    <Link className="action secondary small" to={`/coordination/soutenances${ctx}`}>
                      Consulter les soutenances
                    </Link>
                  </p>
                </div>
              )}
              {!d.archived && (
                <article className="panel todo-panel">
                  <div className="row-head">
                    <h2>Dossiers à traiter</h2>
                    {pending > 0 && (
                      <Link className="more" to={`/coordination/validations${ctx}`}>
                        Toutes les validations
                      </Link>
                    )}
                  </div>
                  {pending > 0 && (
                    <ul className="queue-totals" aria-label="Décisions en attente par catégorie">
                      {(
                        [
                          ['offres', 'Offres', d.pendingOffers],
                          ['entreprises', 'Entreprises', d.pendingCompanies],
                          ['conventions', 'Conventions', d.pendingAgreementsCount],
                        ] as const
                      ).map(([id, label, total]) => (
                        <li key={id}>
                          <Link className="pill" to={`/coordination/validations${ctx}#${id}`}>
                            {label} <strong>{total}</strong>
                          </Link>
                        </li>
                      ))}
                    </ul>
                  )}
                  {pending === 0 ? (
                    <Empty>Aucune décision en attente pour vos filières.</Empty>
                  ) : (
                    <div className="table-wrap">
                      <table className="table responsive">
                        <thead>
                          <tr>
                            <th scope="col">Dossier</th>
                            <th scope="col">Décision attendue</th>
                            <th scope="col">Reçu le</th>
                            <th scope="col">
                              <span className="visually-hidden">Action</span>
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {d.pendingAgreements.map((a) => (
                            <tr key={a.id}>
                              <td>
                                <strong id={`attente-${a.id}`}>Convention · {a.studentName}</strong>
                                <small>
                                  {a.companyName} · {a.programCode} · début le {dateOf(a.startDate)}
                                </small>
                              </td>
                              <td data-label="Décision attendue">
                                <span className="badge wait">Validation de la convention</span>
                              </td>
                              <td data-label="Reçu le">{dateOf(a.submittedAt)}</td>
                              <td>
                                <Link
                                  className="action small"
                                  aria-describedby={`attente-${a.id}`}
                                  state={{ back: { to: `/coordination${ctx}`, label: 'Pilotage' } }}
                                  to={`/dossiers/${a.id}`}
                                >
                                  Examiner
                                </Link>
                              </td>
                            </tr>
                          ))}
                          {d.pendingAgreementsCount > d.pendingAgreements.length && (
                            <tr>
                              <td>
                                <strong>
                                  {plural(
                                    d.pendingAgreementsCount - d.pendingAgreements.length,
                                    'autre convention',
                                    'autres conventions',
                                  )}
                                </strong>
                                <small>Les plus anciennes sont listées ci-dessus</small>
                              </td>
                              <td data-label="Décision attendue">
                                <span className="badge wait">Validation de la convention</span>
                              </td>
                              <td className="none">—</td>
                              <td>
                                <Link
                                  className="action secondary small"
                                  to={`/coordination/validations${ctx}#conventions`}
                                >
                                  Voir la liste
                                </Link>
                              </td>
                            </tr>
                          )}
                          {d.pendingOffers > 0 && (
                            <tr>
                              <td>
                                <strong>{plural(d.pendingOffers, 'offre soumise', 'offres soumises')}</strong>
                                <small>Offres en attente de votre décision</small>
                              </td>
                              <td data-label="Décision attendue">
                                <span className="badge wait">Validation d’offre</span>
                              </td>
                              <td className="none">—</td>
                              <td>
                                <Link className="action small" to={`/coordination/validations${ctx}#offres`}>
                                  Examiner les offres
                                </Link>
                              </td>
                            </tr>
                          )}
                          {d.pendingCompanies > 0 && (
                            <tr>
                              <td>
                                <strong>
                                  {plural(d.pendingCompanies, 'entreprise inscrite', 'entreprises inscrites')}
                                </strong>
                                <small>Comptes en attente de validation</small>
                              </td>
                              <td data-label="Décision attendue">
                                <span className="badge wait">Validation de compte</span>
                              </td>
                              <td className="none">—</td>
                              <td>
                                <Link className="action small" to={`/coordination/validations${ctx}#entreprises`}>
                                  Examiner les entreprises
                                </Link>
                              </td>
                            </tr>
                          )}
                        </tbody>
                      </table>
                    </div>
                  )}
                </article>
              )}
              <h2 className="visually-hidden">Indicateurs de l’année {d.yearLabel}</h2>
              <dl className="metrics">
                <div>
                  <dt>Offres publiées</dt>
                  <dd>{d.publishedOffers}</dd>
                </div>
                <div>
                  <dt>Étudiants placés</dt>
                  <dd>{percent(studentsTotal ? (placedTotal * 100) / studentsTotal : null)}</dd>
                  <dd className="metric-note">
                    {plural(placedTotal, 'étudiant', 'étudiants')} sur {studentsTotal}
                  </dd>
                </div>
                <div>
                  <dt>Conventions à valider</dt>
                  <dd>{d.pendingAgreementsCount}</dd>
                  {d.pendingAgreementsCount > 0 && (
                    <dd className="metric-note">
                      <Link
                        className="action secondary small"
                        to={`/coordination/conventions${query({ yearId, programId, status: 'A_VALIDER' })}`}
                      >
                        Voir les conventions
                      </Link>
                    </dd>
                  )}
                </div>
                <div>
                  <dt>Soutenances à venir</dt>
                  <dd>{d.upcomingDefenses}</dd>
                  <dd className="metric-note">
                    <Link className="action secondary small" to={`/coordination/soutenances${ctx}`}>
                      Voir les soutenances
                    </Link>
                  </dd>
                </div>
              </dl>
              <div className="split dashboard-columns">
                <div className="stack">
                  <article className="panel">
                    <h2 id="placement" tabIndex={-1}>
                      Placement par filière
                    </h2>
                    <div className="table-wrap">
                      <table className="table">
                        <caption className="visually-hidden">
                          Taux de placement : étudiants ayant une convention signée
                        </caption>
                        <thead>
                          <tr>
                            <th scope="col">Filière</th>
                            <th scope="col" className="num">
                              Inscrits
                            </th>
                            <th scope="col" className="num">
                              Convention signée
                            </th>
                            <th scope="col" className="num">
                              Taux
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {d.placement.map((p) => (
                            <tr key={p.programId}>
                              <td>{p.programCode}</td>
                              <td className="num">{p.students}</td>
                              <td className="num">{p.placed}</td>
                              <td className="num">{percent(p.rate)}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </article>
                  <article className="panel">
                    <h2>Offres et conventions par état</h2>
                    <div className="table-wrap">
                      <table className="table">
                        <thead>
                          <tr>
                            <th scope="col">Offres</th>
                            <th scope="col" className="num">
                              Nombre
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {Object.entries(d.offersByStatus).map(([k, v]) => (
                            <tr key={k}>
                              <td>{status('OFFER', k).label}</td>
                              <td className="num">{v}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                    <div className="table-wrap">
                      <table className="table">
                        <thead>
                          <tr>
                            <th scope="col">Conventions</th>
                            <th scope="col" className="num">
                              Nombre
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          {Object.entries(d.agreementsByStatus).map(([k, v]) => (
                            <tr key={k}>
                              <td>{status('AGR', k).label}</td>
                              <td className="num">{v}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </article>
                </div>
                <div className="stack">
                  <article className="panel">
                    <h2 id="encadrants" tabIndex={-1}>
                      Charge des encadrants
                    </h2>
                    <p className="muted">Étudiants encadrés / plafond</p>
                    {d.supervisorLoad.length === 0 ? (
                      <Empty>Aucun enseignant.</Empty>
                    ) : (
                      <Bars
                        title="Charge des encadrants"
                        rows={d.supervisorLoad.map((t) => ({
                          label: t.fullName,
                          value: t.supervised,
                          max: t.maxSupervised,
                          text: `${t.supervised} / ${t.maxSupervised}`,
                          over: t.supervised >= t.maxSupervised,
                        }))}
                      />
                    )}
                  </article>
                  <article className="panel">
                    <h2>Offres publiées par secteur</h2>
                    {d.sectors.length === 0 ? (
                      <Empty>Aucune offre publiée.</Empty>
                    ) : (
                      <Bars
                        title="Offres publiées par secteur"
                        rows={d.sectors.map((s) => ({
                          label: s.label,
                          value: s.count,
                          max: maxSector,
                          text: String(s.count),
                        }))}
                      />
                    )}
                    <h2 style={{ marginTop: '1.2rem' }}>Offres publiées par ville</h2>
                    {d.cities.length === 0 ? (
                      <Empty>Aucune offre publiée.</Empty>
                    ) : (
                      <Bars
                        title="Offres publiées par ville"
                        rows={d.cities.map((s) => ({
                          label: s.label,
                          value: s.count,
                          max: maxCity,
                          text: String(s.count),
                        }))}
                      />
                    )}
                  </article>
                  <article className="panel">
                    <h2 id="exports" tabIndex={-1}>
                      Exports CSV
                    </h2>
                    <p className="muted">
                      Périmètre identique au tableau : année {d.yearLabel}
                      {programId
                        ? `, filière ${me.programs.find((p) => String(p.id) === programId)?.code ?? 'choisie'}`
                        : ', vos filières'}
                      .
                    </p>
                    <ul className="doc-list">
                      {EXPORTS.map(([k, l]) => (
                        <li key={k}>
                          <a className="doc-link" href={`/api/v1/coordination/exports/${k}${ctx}`} download>
                            <span className="doc-kind" aria-hidden="true">
                              CSV
                            </span>
                            {l}
                          </a>
                        </li>
                      ))}
                    </ul>
                  </article>
                </div>
              </div>
            </>
          );
        }}
      </DataState>
    </>
  );
}
