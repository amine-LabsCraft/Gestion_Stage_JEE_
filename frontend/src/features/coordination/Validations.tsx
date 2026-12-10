import { useEffect, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { AgreementRow, CompanyRow, OfferDetail, PendingOffer } from '../../api/types';
import { Badge, DataState, Empty, ErrorSummary, Field, PageIntro, Tag } from '../../components/ui';
import { civil, civilShort, dateOf, plural } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { OfferSummary } from '../student/OfferView';

/** File des validations : offres par filière (RG7), entreprises (F1.6) et conventions (F4.3). */
export function ValidationsPage() {
  const offers = useLoad(() => api.get<PendingOffer[]>('/coordination/offers/pending'), []);
  const companies = useLoad(() => api.get<CompanyRow[]>('/coordination/companies?status=EN_ATTENTE'), []);
  const agreements = useLoad(() => api.get<AgreementRow[]>('/agreements?status=A_VALIDER'), []);
  const { hash } = useLocation();
  useEffect(() => {
    // Lien direct depuis le pilotage (#offres, #entreprises, #conventions) : la section visée reçoit le focus.
    const target = hash ? document.getElementById(hash.slice(1)) : null;
    target?.scrollIntoView({ block: 'start' });
    target?.focus({ preventScroll: true });
  }, [hash]);
  return (
    <>
      <PageIntro title="Validations" scope="Espace coordinateur" text="Les décisions motivées sont notifiées aux intéressés et inscrites à l’historique." />
      <div className="stack">
        <article className="panel" id="offres" tabIndex={-1}>
          <h2>Offres à valider</h2>
          <DataState state={offers}>
            {(rows) => rows.length === 0 ? <Empty>Aucune offre en attente pour vos filières.</Empty> : (
              <div className="table-wrap"><table className="table responsive">
                <thead><tr><th scope="col">Offre</th><th scope="col">Filières à décider</th><th scope="col">Période</th><th scope="col">Tour</th></tr></thead>
                <tbody>{rows.map((o) => (
                  <tr key={o.id}>
                    <td><strong><Link to={`/coordination/offres/${o.id}`}>{o.title}</Link></strong><small>{o.companyName} · {OFFER_TYPES[o.type]} · {plural(o.places, 'place', 'places')}</small>
                      {o.companyStatus !== 'VALIDEE' && <small><Tag tone="wait">Entreprise non validée</Tag></small>}</td>
                    <td data-label="Filières">{o.myPendingPrograms.join(', ')}<small>Ciblées : {o.programs.join(', ')}</small></td>
                    <td data-label="Période">{civilShort(o.startDate)} · {o.durationMonths} mois<small>Limite {civilShort(o.deadline)}</small></td>
                    <td data-label="Tour">{o.round}</td>
                  </tr>
                ))}</tbody>
              </table></div>
            )}
          </DataState>
        </article>
        <article className="panel" id="entreprises" tabIndex={-1}>
          <h2>Entreprises à valider</h2>
          <DataState state={companies}>
            {(rows) => rows.length === 0 ? <Empty>Aucune inscription d’entreprise en attente.</Empty> : rows.map((c) => <CompanyDecision key={c.id} c={c} reload={companies.reload} />)}
          </DataState>
        </article>
        <article className="panel" id="conventions" tabIndex={-1}>
          <h2>Conventions à valider</h2>
          <DataState state={agreements}>
            {(rows) => rows.length === 0 ? <Empty>Aucune convention soumise.</Empty> : (
              <div className="table-wrap"><table className="table responsive">
                <thead><tr><th scope="col">Étudiant</th><th scope="col">Entreprise</th><th scope="col">Début</th><th scope="col">Soumise le</th></tr></thead>
                <tbody>{rows.map((g) => (
                  <tr key={g.id}><td><strong><Link to={`/dossiers/${g.id}`}>{g.studentName}</Link></strong><small>{g.programCode} · {OFFER_TYPES[g.offerType]}</small></td>
                    <td data-label="Entreprise">{g.companyName}</td><td data-label="Début">{civil(g.startDate)}</td><td data-label="Soumise le">{dateOf(g.submittedAt)}</td></tr>
                ))}</tbody>
              </table></div>
            )}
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
  const state = useLoad(() => api.get<OfferDetail>(`/coordination/offers/${id}`), [id]);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  return (
    <DataState state={state}>
      {(o) => (
        <>
          <PageIntro title={o.title} back={{ to: '/coordination/validations', label: 'Validations' }} scope={`${o.companyName} · ${OFFER_TYPES[o.type]}`} actions={<Badge kind="OFFER" value={o.status} />} />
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
