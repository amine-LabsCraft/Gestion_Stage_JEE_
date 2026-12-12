import { useState } from 'react';
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { ApplicationRow } from '../../api/types';
import { Badge, ConfirmDialog, DataState, Def, DocLink, Empty, ErrorSummary, Field, PageIntro } from '../../components/ui';
import { casablancaToIso, civil, dateOf, dateTime, plural } from '../../lib/format';
import { OFFER_TYPES, status } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';

const STATUSES = ['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN', 'ACCEPTEE', 'CONFIRMEE', 'REFUSEE', 'RETIREE', 'EXPIREE', 'ANNULEE'];

export function CompanyApplicationsPage() {
  const [params, setParams] = useSearchParams();
  const st = params.get('status') ?? '';
  const offerId = params.get('offerId') ?? '';
  const filters = query({ offerId, status: st });
  const state = useLoad(() => api.get<ApplicationRow[]>(`/company/applications${filters}`), [filters]);
  return (
    <>
      <PageIntro title="Candidatures reçues" text={offerId ? state.data?.[0]?.offerTitle : undefined} />
      <div className="list-filters">
        <label className="field">État
          <select value={st} onChange={(e) => setParams(query({ offerId, status: e.target.value }))}>
            <option value="">Tous les états</option>
            {STATUSES.map((s) => <option key={s} value={s}>{status('APP', s).label}</option>)}
          </select>
        </label>
        {offerId && <Link className="action secondary" to={`/entreprise/candidatures${query({ status: st })}`}>Toutes les offres</Link>}
      </div>
      <article className="panel">
        <DataState state={state}>
          {(rows) => (
            <>
              <h2 role="status">{plural(rows.length, 'candidature', 'candidatures')}</h2>
              {rows.length === 0 ? <Empty>Aucune candidature{st ? ' dans cet état' : ''}.</Empty> : (
                <div className="table-wrap"><table className="table responsive">
                  <thead><tr><th scope="col">Candidat</th><th scope="col">Offre</th><th scope="col">État</th><th scope="col">Prochaine étape</th></tr></thead>
                  <tbody>{rows.map((a) => (
                    <tr key={a.id}>
                      <td><strong><Link to={`/entreprise/candidatures/${a.id}${filters}`}>{a.studentName}</Link></strong><small>{a.programCode} · {a.level}e année</small></td>
                      <td data-label="Offre">{a.offerTitle}<small>{OFFER_TYPES[a.offerType]}</small></td>
                      <td data-label="État"><Badge kind="APP" value={a.status} /></td>
                      <td data-label="Suite">{nextStep(a)}</td>
                    </tr>
                  ))}</tbody>
                </table></div>
              )}
            </>
          )}
        </DataState>
      </article>
    </>
  );
}

function nextStep(a: ApplicationRow): string {
  switch (a.status) {
    case 'SOUMISE': return 'Examiner le dossier';
    case 'EN_EXAMEN': return 'Fixer un entretien ou répondre';
    case 'ENTRETIEN': return a.interviewAt ? `Entretien le ${dateTime(a.interviewAt)}` : 'Entretien';
    case 'ACCEPTEE': return `Confirmation de l’étudiant avant le ${dateOf(a.expiresAt)}`;
    case 'EXPIREE': return 'Délai de confirmation dépassé : la place est libérée';
    case 'CONFIRMEE': return 'Compléter la convention';
    default: return '—';
  }
}

export function CompanyApplicationPage() {
  const { id } = useParams();
  const { search, state: origin } = useLocation();
  const state = useLoad(() => api.get<ApplicationRow>(`/applications/${id}`), [id]);
  const submit = useSubmit();
  const announce = useAnnounce();
  const [interview, setInterview] = useState({ at: '', location: '', videoLink: '' });
  const [reason, setReason] = useState('');
  const [dialog, setDialog] = useState<'accept' | 'reject' | null>(null);
  const done = (m: string) => () => { announce(m); setDialog(null); state.reload(); };

  return (
    <DataState state={state}>
      {(a) => (
        <>
          <PageIntro title={a.studentName} back={origin?.back ?? { to: '/entreprise/candidatures' + search, label: 'Candidatures' }}
            scope={`${a.offerTitle} · ${OFFER_TYPES[a.offerType]}`} actions={<Badge kind="APP" value={a.status} />} />
          <div className="split">
            <article className="panel">
              <h2>Dossier du candidat</h2>
              <Def items={[
                ['Filière', `${a.programCode} · ${a.level}e année${a.finalYear ? ' (dernière année)' : ''}`],
                ['Numéro', a.studentNumber], ['E-mail', a.studentEmail], ['Compétences', a.skills ?? '—'], ['Liens', a.links ?? '—'],
                ['Reçue le', dateTime(a.submittedAt)], ['Pièces', <span className="doc-row"><DocLink id={a.cvDocumentId}>CV</DocLink><DocLink id={a.letterDocumentId}>Lettre de motivation</DocLink></span>],
              ]} />
              {a.message && <><h3 style={{ marginTop: '1rem' }}>Message</h3><p className="prose">{a.message}</p></>}
              {a.status === 'REFUSEE' && <p className="error" style={{ marginTop: '1rem' }}>Motif du refus : {a.rejectionReason}</p>}
            </article>
            <div className="dossier-aside stack">
              <article className={`panel ${['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN'].includes(a.status) ? 'focus' : ''}`}>
                <h2>{['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN'].includes(a.status) ? 'Décision' : 'Suivi'}</h2>
                <ErrorSummary error={submit.error} form="app" labels={{ scheduledAt: 'Date de l’entretien', reason: 'Motif', videoLink: 'Lien' }} />
                {a.status === 'SOUMISE' && (
                  <button type="button" className="action" disabled={submit.pending} onClick={() => void submit.run(() => api.post(`/applications/${a.id}/review`), done('Candidature en examen.'))}>Mettre en examen</button>
                )}
                {['EN_EXAMEN', 'ENTRETIEN'].includes(a.status) && (
                  <>
                    <form noValidate onSubmit={(e) => { e.preventDefault(); void submit.run(() => api.post(`/applications/${a.id}/interview`, {
                      scheduledAt: interview.at ? casablancaToIso(interview.at) : null, location: interview.location || null, videoLink: interview.videoLink || null,
                    }), done('Entretien fixé ; le candidat est notifié.')); }}>
                      <h3>{a.status === 'ENTRETIEN' ? 'Reprogrammer l’entretien' : 'Fixer un entretien'}</h3>
                      {a.interviewAt && <p>Actuellement le {dateTime(a.interviewAt)}</p>}
                      <Field form="app" name="scheduledAt" label="Date et heure (Casablanca)" error={submit.error}>{(p) => <input {...p} type="datetime-local" value={interview.at} onChange={(e) => setInterview({ ...interview, at: e.target.value })} />}</Field>
                      <Field form="app" name="location" label="Lieu" error={submit.error}>{(p) => <input {...p} value={interview.location} onChange={(e) => setInterview({ ...interview, location: e.target.value })} />}</Field>
                      <Field form="app" name="videoLink" label="Lien de visioconférence (https)" error={submit.error}>{(p) => <input {...p} type="url" value={interview.videoLink} onChange={(e) => setInterview({ ...interview, videoLink: e.target.value })} />}</Field>
                      <div className="actions"><button className="action secondary" type="submit" disabled={!interview.at || submit.pending}>Enregistrer l’entretien</button></div>
                    </form>
                    <div className="actions">
                      <button type="button" className="action" onClick={() => setDialog('accept')}>Accepter</button>
                      <button type="button" className="action secondary" onClick={() => setDialog('reject')}>Refuser</button>
                    </div>
                  </>
                )}
                {a.status === 'ACCEPTEE' && <p>L’étudiant doit confirmer avant le {dateTime(a.expiresAt)}. Sans réponse, la place est libérée (RG22).</p>}
                {a.status === 'CONFIRMEE' && a.agreementId && <><p>Stage confirmé : la convention est à compléter.</p><p className="actions"><Link className="action" to={`/dossiers/${a.agreementId}`}>Compléter la convention</Link></p></>}
                {['REFUSEE', 'RETIREE', 'EXPIREE', 'ANNULEE'].includes(a.status) && <p className="muted">Aucune action possible.</p>}
                <p className="muted" style={{ marginTop: '.8rem' }}>Stage du {civil(a.startDate)} au {civil(a.endDate)} · {a.city}</p>
              </article>
            </div>
          </div>
          <ConfirmDialog open={dialog === 'accept'} title="Accepter la candidature" confirmLabel="Accepter" pending={submit.pending} error={submit.error}
            onClose={() => setDialog(null)} onConfirm={() => void submit.run(() => api.post(`/applications/${a.id}/accept`), done('Candidature acceptée ; une place est réservée.'))}>
            <p>Une place de l’offre est réservée pour {a.studentName}, qui dispose du délai de confirmation fixé par la coordination (RG22, RG46) ; la date limite s’affiche après l’acceptation. Si toutes les places sont réservées, l’acceptation est refusée (RG20).</p>
          </ConfirmDialog>
          <ConfirmDialog open={dialog === 'reject'} title="Refuser la candidature" confirmLabel="Refuser" danger pending={submit.pending} error={submit.error}
            onClose={() => setDialog(null)} onConfirm={() => void submit.run(() => api.post(`/applications/${a.id}/reject`, { reason }), done('Candidature refusée ; le candidat est notifié.'))}>
            <p>Le motif est communiqué au candidat (RG19).</p>
            <div className="field" style={{ marginTop: '.6rem' }}><label htmlFor="reject-reason">Motif du refus</label>
              <textarea id="reject-reason" maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} /></div>
          </ConfirmDialog>
        </>
      )}
    </DataState>
  );
}
