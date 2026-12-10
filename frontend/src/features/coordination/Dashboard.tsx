import { Link, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { CoordinatorDashboard } from '../../api/types';
import { DataState, Empty, PageIntro } from '../../components/ui';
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
function Bars({ title, rows, unit = '' }: { title: string; rows: { label: string; value: number; max: number; text: string; over?: boolean }[]; unit?: string }) {
  return (
    <figure>
      <figcaption className="visually-hidden">{title}{unit}</figcaption>
      <ul className="bars">
        {rows.map((r) => (
          <li key={r.label}><span title={r.label}>{r.label}</span>
            <span className={`track ${r.over ? 'over' : ''}`} aria-hidden="true"><i style={{ width: `${r.max ? Math.min(100, (r.value / r.max) * 100) : 0}%` }} /></span>
            <strong>{r.text}</strong></li>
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
  const state = useLoad(() => api.get<CoordinatorDashboard>(`/coordination/dashboard${query({ yearId, programId })}`), [yearId, programId]);
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v); else next.delete(k);
    setParams(next);
  };
  const exportQuery = query({ yearId, programId });
  return (
    <>
      <PageIntro title="Pilotage des stages" scope={`Espace coordinateur · ${me.programs.map((p) => p.code).join(', ')}`}
        text="Validations en attente, placement, charge d’encadrement et exports." actions={
          <div className="intro-actions">
            <label className="field">Année universitaire
              <select value={yearId} onChange={(e) => set('yearId', e.target.value)}>
                {me.years.map((y) => <option key={y.id} value={y.current ? '' : y.id}>{y.label}{y.status === 'ARCHIVED' ? ' · archivée' : y.current ? ' · courante' : ''}</option>)}
              </select>
            </label>
            {me.programs.length > 1 && (
              <label className="field">Filière
                <select value={programId} onChange={(e) => set('programId', e.target.value)}>
                  <option value="">Toutes mes filières</option>
                  {me.programs.map((p) => <option key={p.id} value={p.id}>{p.code}</option>)}
                </select>
              </label>
            )}
          </div>} />
      <DataState state={state}>
        {(d) => {
          const placedTotal = d.placement.reduce((a, p) => a + p.placed, 0);
          const studentsTotal = d.placement.reduce((a, p) => a + p.students, 0);
          const maxSector = Math.max(1, ...d.sectors.map((s) => s.count));
          const maxCity = Math.max(1, ...d.cities.map((s) => s.count));
          const ctx = query({ yearId });
          const pending = d.pendingOffers + d.pendingCompanies + d.pendingAgreementsCount;
          return (
            <>
              {d.archived && (
                <div className="warning archived-note" role="status">
                  <p><strong>Année {d.yearLabel} archivée : lecture seule (RG48).</strong> Aucune validation ni modification n’est possible ;
                    les chiffres, les listes et les exports restent consultables.</p>
                  <p className="actions">
                    <Link className="action secondary small" to={`/coordination/conventions${ctx}`}>Consulter les conventions</Link>
                    <Link className="action secondary small" to={`/coordination/soutenances${ctx}`}>Consulter les soutenances</Link>
                  </p>
                </div>
              )}
              {!d.archived && (
                <article className="panel todo-panel">
                  <div className="row-head"><h2>Dossiers à traiter</h2>{pending > 0 && <Link className="more" to="/coordination/validations">Toutes les validations</Link>}</div>
                  {pending === 0 ? <Empty>Aucune décision en attente pour vos filières.</Empty> : (
                    <div className="table-wrap"><table className="table responsive">
                      <thead><tr><th scope="col">Dossier</th><th scope="col">Décision attendue</th><th scope="col">Reçu le</th><th scope="col"><span className="visually-hidden">Action</span></th></tr></thead>
                      <tbody>
                        {d.pendingAgreements.map((a) => (
                          <tr key={a.id}><td><strong>Convention · {a.studentName}</strong><small>{a.companyName} · {a.programCode} · début le {dateOf(a.startDate)}</small></td>
                            <td data-label="Décision attendue"><span className="badge wait">Validation de la convention</span></td><td data-label="Reçu le">{dateOf(a.submittedAt)}</td>
                            <td><Link className="action small" to={`/dossiers/${a.id}`}>Examiner</Link></td></tr>
                        ))}
                        {d.pendingAgreementsCount > d.pendingAgreements.length && (
                          <tr><td><strong>{plural(d.pendingAgreementsCount - d.pendingAgreements.length, 'autre convention', 'autres conventions')}</strong><small>Les plus anciennes sont listées ci-dessus</small></td>
                            <td data-label="Décision attendue"><span className="badge wait">Validation de la convention</span></td><td>—</td>
                            <td><Link className="action secondary small" to="/coordination/validations#conventions">Voir la liste</Link></td></tr>
                        )}
                        {d.pendingOffers > 0 && (
                          <tr><td><strong>{plural(d.pendingOffers, 'offre soumise', 'offres soumises')}</strong><small>Décision par filière pour vos filières (RG7)</small></td>
                            <td data-label="Décision attendue"><span className="badge wait">Validation d’offre</span></td><td>—</td>
                            <td><Link className="action small" to="/coordination/validations#offres">Examiner les offres</Link></td></tr>
                        )}
                        {d.pendingCompanies > 0 && (
                          <tr><td><strong>{plural(d.pendingCompanies, 'entreprise inscrite', 'entreprises inscrites')}</strong><small>Comptes en attente de validation (F1.6)</small></td>
                            <td data-label="Décision attendue"><span className="badge wait">Validation de compte</span></td><td>—</td>
                            <td><Link className="action small" to="/coordination/validations#entreprises">Examiner les entreprises</Link></td></tr>
                        )}
                      </tbody>
                    </table></div>
                  )}
                </article>
              )}
              <h2 className="visually-hidden">Indicateurs de l’année {d.yearLabel}</h2>
              <dl className="metrics">
                <div><dt>Offres publiées, ouvertes aux candidatures</dt><dd>{d.publishedOffers}</dd></div>
                <div><dt>Étudiants placés (convention signée)</dt><dd>{percent(studentsTotal ? (placedTotal * 100) / studentsTotal : null)}</dd>
                  <dd className="metric-note">{plural(placedTotal, 'étudiant', 'étudiants')} sur {studentsTotal}</dd></div>
                <div><dt>Conventions en attente de validation</dt><dd>{d.pendingAgreementsCount}</dd>
                  {d.pendingAgreementsCount > 0 && <dd className="metric-note"><Link to={`/coordination/conventions${query({ yearId, status: 'A_VALIDER' })}`}>Voir les conventions</Link></dd>}</div>
                <div><dt>Soutenances planifiées à venir</dt><dd>{d.upcomingDefenses}</dd>
                  <dd className="metric-note"><Link to={`/coordination/soutenances${ctx}`}>Voir les soutenances</Link></dd></div>
              </dl>
              <div className="split">
                <div className="stack">
                  <article className="panel">
                    <h2>Placement par filière</h2>
                    <div className="table-wrap"><table className="table">
                      <caption className="visually-hidden">Taux de placement : étudiants ayant une convention signée</caption>
                      <thead><tr><th scope="col">Filière</th><th scope="col" className="num">Inscrits</th><th scope="col" className="num">Convention signée</th><th scope="col" className="num">Taux</th></tr></thead>
                      <tbody>{d.placement.map((p) => <tr key={p.programId}><td>{p.programCode}</td><td className="num">{p.students}</td><td className="num">{p.placed}</td><td className="num">{percent(p.rate)}</td></tr>)}</tbody>
                    </table></div>
                  </article>
                  <article className="panel">
                    <h2>Offres et conventions par état</h2>
                    <div className="table-wrap"><table className="table">
                      <thead><tr><th scope="col">Offres</th><th scope="col" className="num">Nombre</th></tr></thead>
                      <tbody>{Object.entries(d.offersByStatus).map(([k, v]) => <tr key={k}><td>{status('OFFER', k).label}</td><td className="num">{v}</td></tr>)}</tbody>
                    </table></div>
                    <div className="table-wrap"><table className="table">
                      <thead><tr><th scope="col">Conventions</th><th scope="col" className="num">Nombre</th></tr></thead>
                      <tbody>{Object.entries(d.agreementsByStatus).map(([k, v]) => <tr key={k}><td>{status('AGR', k).label}</td><td className="num">{v}</td></tr>)}</tbody>
                    </table></div>
                  </article>
                </div>
                <div className="stack">
                  <article className="panel">
                    <h2>Charge des encadrants</h2>
                    <p className="muted">Étudiants encadrés / plafond</p>
                    {d.supervisorLoad.length === 0 ? <Empty>Aucun enseignant.</Empty> : (
                      <Bars title="Charge des encadrants" rows={d.supervisorLoad.map((t) => ({ label: t.fullName, value: t.supervised, max: t.maxSupervised, text: `${t.supervised} / ${t.maxSupervised}`, over: t.supervised >= t.maxSupervised }))} />
                    )}
                  </article>
                  <article className="panel">
                    <h2>Offres publiées par secteur</h2>
                    {d.sectors.length === 0 ? <Empty>Aucune offre publiée.</Empty> : <Bars title="Offres publiées par secteur" rows={d.sectors.map((s) => ({ label: s.label, value: s.count, max: maxSector, text: String(s.count) }))} />}
                    <h2 style={{ marginTop: '1.2rem' }}>Offres publiées par ville</h2>
                    {d.cities.length === 0 ? <Empty>Aucune offre publiée.</Empty> : <Bars title="Offres publiées par ville" rows={d.cities.map((s) => ({ label: s.label, value: s.count, max: maxCity, text: String(s.count) }))} />}
                  </article>
                  <article className="panel">
                    <h2>Exports CSV</h2>
                    <p className="muted">Périmètre identique au tableau : année {d.yearLabel}{programId ? `, filière ${me.programs.find((p) => String(p.id) === programId)?.code ?? 'choisie'}` : ', vos filières'}.</p>
                    <ul className="doc-list">{EXPORTS.map(([k, l]) => <li key={k}><a className="doc-link" href={`/api/v1/coordination/exports/${k}${exportQuery}`} download><span className="doc-kind" aria-hidden="true">CSV</span>{l}</a></li>)}</ul>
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
