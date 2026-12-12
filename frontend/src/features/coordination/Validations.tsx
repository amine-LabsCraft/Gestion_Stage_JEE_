import { useEffect, useState } from 'react';
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { AgreementRow, CompanyRow, OfferDetail, PendingPage } from '../../api/types';
import { Badge, DataState, Empty, ErrorSummary, Field, PageIntro, Tag } from '../../components/ui';
import { civil, civilShort, dateOf, plural } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { ProgramSelect, useSelectedProgram } from '../../components/ProgramSelect';
import { useEffectiveYear } from '../../components/YearSelect';
import { useMe } from '../../session/session';
import { OfferSummary } from '../student/OfferView';

const PAGE_SIZE = 20;

/** File des validations : offres par filière (RG7), entreprises (F1.6) et conventions (F4.3). */
export function ValidationsPage() {
  const { hash, search } = useLocation();
  const [params, setParams] = useSearchParams();
  const page = Math.max(0, Number(params.get('page') ?? '0') || 0);
  const me = useMe();
  const program = useSelectedProgram();
  const yearId = useEffectiveYear(params.get('yearId') ?? '');
  const year = me.years.find((item) => String(item.id) === yearId);
  const archived = year?.status === 'ARCHIVED';

  // Une seule lecture serveur : année, filière et tour filtrés avant pagination, total sur toute la sélection (D02).
  const offers = useLoad(() => api.get<PendingPage>(`/coordination/offers/pending-decisions${query({
    yearId, programId: program ? String(program.id) : '', page: String(page), size: String(PAGE_SIZE) })}`),
  [yearId, program?.id, page]);
  const goTo = (next: number) => {
    const copy = new URLSearchParams(params);
    if (next > 0) copy.set('page', String(next)); else copy.delete('page');
    setParams(copy);
  };
  const companies = useLoad(() => api.get<CompanyRow[]>('/coordination/companies?status=EN_ATTENTE'), []);
  const agreements = useLoad(() => api.get<AgreementRow[]>(`/agreements${query({ yearId, status: 'A_VALIDER' })}`), [yearId]);
  const ready = !offers.loading && !agreements.loading && !companies.loading;
  useEffect(() => {
    // Lien direct depuis le pilotage (#offres, #entreprises, #conventions) : la section visée reçoit le focus.
    if (!ready) return;
    const target = hash ? document.getElementById(hash.slice(1)) : null;
    target?.scrollIntoView({ block: 'start' });
    target?.focus({ preventScroll: true });
  }, [hash, ready]);
  return (
    <>
      <PageIntro title="Validations" scope={year?.label} actions={<ProgramSelect />}
        back={{ to: '/coordination' + search, label: 'Pilotage' }} />
      {archived && <p className="warning">Année archivée, en lecture seule.</p>}
      <div className="stack">
        <article className="panel" id="offres" tabIndex={-1}>
          <h2>Offres à valider</h2>
          <DataState state={offers}>
            {(data) => {
              const rows = data.items;
              const pages = Math.max(1, Math.ceil(data.total / data.size));
              return <>
                <p className="muted">{plural(data.total, 'offre attend votre décision', 'offres attendent votre décision')}.</p>
                {rows.length === 0 ? <Empty>Aucune offre en attente pour la sélection.</Empty> : (
              <div className="table-wrap"><table className="table responsive">
                <thead><tr><th scope="col">Offre</th><th scope="col">Filières à décider</th><th scope="col">Période</th><th scope="col">Tour</th></tr></thead>
                <tbody>{rows.map((o) => (
                  <tr key={o.id}>
                    <td><strong><Link to={`/coordination/offres/${o.id}${search}`}>{o.title}</Link></strong><small>{o.companyName} · {OFFER_TYPES[o.type]} · {plural(o.places, 'place', 'places')}</small>
                      {o.companyStatus !== 'VALIDEE' && <small><Tag tone="wait">Entreprise non validée</Tag></small>}</td>
                    <td data-label="Filières">{o.myPendingPrograms.join(', ')}<small>Ciblées : {o.programs.join(', ')}</small></td>
                    <td data-label="Période">{civilShort(o.startDate)} · {o.durationMonths} mois<small>Limite {civilShort(o.deadline)}</small></td>
                    <td data-label="Tour">{o.round}</td>
                  </tr>
                ))}</tbody>
              </table></div>
                )}
                {pages > 1 && (
                  <nav className="pagination" aria-label="Pages des offres à valider">
                    <span>Page {Math.min(page, pages - 1) + 1} sur {pages}</span>
                    <div className="pagination-actions">
                      <button className="action secondary" type="button" disabled={page === 0} onClick={() => goTo(page - 1)}>Précédente</button>
                      <button className="action secondary" type="button" disabled={page >= pages - 1} onClick={() => goTo(page + 1)}>Suivante</button>
                    </div>
                  </nav>
                )}
              </>;
            }}
          </DataState>
        </article>
        {!archived && <article className="panel" id="entreprises" tabIndex={-1}>
          <h2>Entreprises à valider</h2>
          <p className="muted">Les inscriptions d’entreprises sont communes à toutes les filières.</p>
          <DataState state={companies}>
            {(rows) => rows.length === 0 ? <Empty>Aucune inscription d’entreprise en attente.</Empty> : rows.map((c) => <CompanyDecision key={c.id} c={c} reload={companies.reload} />)}
          </DataState>
        </article>}
        <article className="panel" id="conventions" tabIndex={-1}>
          <h2>Conventions à valider</h2>
          <DataState state={agreements}>
            {(data) => {
              const rows = program ? data.filter((row) => row.programCode === program.code) : data;
              return rows.length === 0 ? <Empty>Aucune convention soumise.</Empty> : (
              <div className="table-wrap"><table className="table responsive">
                <thead><tr><th scope="col">Étudiant</th><th scope="col">Entreprise</th><th scope="col">Début</th><th scope="col">Soumise le</th></tr></thead>
                <tbody>{rows.map((g) => (
                  <tr key={g.id}><td><strong><Link to={`/dossiers/${g.id}`} state={{ back: { to: `/coordination/validations${search}#conventions`, label: 'Validations' } }}>{g.studentName}</Link></strong><small>{g.programCode} · {OFFER_TYPES[g.offerType]}</small></td>
                    <td data-label="Entreprise">{g.companyName}</td><td data-label="Début">{civil(g.startDate)}</td><td data-label="Soumise le">{dateOf(g.submittedAt)}</td></tr>
                ))}</tbody>
              </table></div>
              );
            }}
          </DataState>
        </article>
      </div>
    </>
  );
}

function CompanyDecision({ c, reload }: { c: CompanyRow; reload: () => void }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  const id = `company-${c.id}`;
  const decide = (approve: boolean) => void submit.run(() => api.post(`/coordination/companies/${c.id}/decision`, { approve, reason }),
    () => { announce(approve ? `${c.name} validée.` : `${c.name} refusée.`); reload(); });
  return (
    <div className="item">
      <div className="item-head"><h3>{c.name}</h3><span className="muted">Inscrite le {dateOf(c.createdAt)}</span></div>
      <p>{c.sector} · {c.city} · responsable : {c.manager} ({c.managerEmail})</p>
      {submit.error && <p className="error" role="alert">{submit.error.message}</p>}
      <div className="field"><label htmlFor={id}>Motif en cas de refus</label><input id={id} value={reason} onChange={(e) => setReason(e.target.value)} /></div>
      <div className="actions">
        <button type="button" className="action small" disabled={submit.pending} onClick={() => decide(true)}>Valider l’entreprise</button>
        <button type="button" className="action secondary small" disabled={submit.pending} onClick={() => decide(false)}>Refuser</button>
      </div>
    </div>
  );
}

export function CoordinatorOfferPage() {
  const { id } = useParams();
  const { search } = useLocation();
  const state = useLoad(() => api.get<OfferDetail>(`/coordination/offers/${id}`), [id]);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  return (
    <DataState state={state}>
      {(o) => (
        <>
          <PageIntro title={o.title} back={{ to: `/coordination/validations${search}#offres`, label: 'Validations' }} scope={`${o.companyName} · ${OFFER_TYPES[o.type]}`} actions={<Badge kind="OFFER" value={o.status} />} />
          <div className="split">
            <OfferSummary o={o} />
            <div className="dossier-aside stack">
              {o.status === 'EN_ATTENTE' && !o.yearArchived && (
                <form className="panel focus" noValidate onSubmit={(e) => e.preventDefault()}>
                  <h2>Décision</h2>
                  <p>Votre décision vaut pour vos filières. L’offre est publiée quand toutes les filières ciblées l’ont approuvée ; un refus la renvoie à l’entreprise.</p>
                  <ErrorSummary error={submit.error} form="review" labels={{ reason: 'Motif' }} />
                  <Field form="review" name="reason" label="Motif (obligatoire en cas de refus)" error={submit.error}>{(p) => <textarea {...p} value={reason} onChange={(e) => setReason(e.target.value)} />}</Field>
                  <div className="actions">
                    <button type="button" className="action" disabled={submit.pending} onClick={() => void submit.run(() => api.post(`/coordination/offers/${o.id}/decision`, { approve: true, reason: reason || null }), () => { announce('Offre approuvée.'); state.reload(); })}>Approuver</button>
                    <button type="button" className="action" disabled={submit.pending} onClick={() => void submit.run(() => api.post(`/coordination/offers/${o.id}/decision`, { approve: false, reason }), () => { announce('Offre refusée ; l’entreprise est notifiée.'); state.reload(); })}>Refuser</button>
                  </div>
                </form>
              )}
              <article className="panel">
                <h2 className="small">Historique des décisions</h2>
                {o.reviews.length === 0 ? <Empty>Aucune décision.</Empty> : o.reviews.map((r) => (
                  <div className="item" key={r.program + r.round + r.decidedAt}><p><strong>{r.program}</strong> · tour {r.round} · {r.decision === 'APPROUVEE' ? 'approuvée' : 'refusée'} par {r.coordinator} le {dateOf(r.decidedAt)}</p>{r.reason && <p>{r.reason}</p>}</div>
                ))}
              </article>
            </div>
          </div>
        </>
      )}
    </DataState>
  );
}
