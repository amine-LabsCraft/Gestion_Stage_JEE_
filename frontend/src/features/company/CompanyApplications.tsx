import { useState } from 'react';
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom';
import { api, query } from '../../api/client';
import type { ApplicationRow } from '../../api/types';
import {
  Badge,
  ConfirmDialog,
  DataState,
  Def,
  DocLink,
  Empty,
  ErrorSummary,
  Field,
  JumpLink,
  PageIntro,
} from '../../components/ui';
import { casablancaToIso, civil, dateOf, dateTime, isoToCasablanca, plural } from '../../lib/format';
import { OFFER_TYPES, status } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { matches } from '../../lib/search';
import { useAnnounce } from '../../session/announce';

const STATUSES = [
  'SOUMISE',
  'EN_EXAMEN',
  'ENTRETIEN',
  'ACCEPTEE',
  'CONFIRMEE',
  'REFUSEE',
  'RETIREE',
  'EXPIREE',
  'ANNULEE',
];

/** Le serveur renvoie toutes les candidatures de l’entreprise : la recherche locale porte donc sur la liste complète. */
export function CompanyApplicationsPage() {
  const [params, setParams] = useSearchParams();
  const { search: address } = useLocation();
  const st = params.get('status') ?? '';
  const offerId = params.get('offerId') ?? '';
  const search = params.get('q') ?? '';
  const filters = query({ offerId, status: st });
  const state = useLoad(() => api.get<ApplicationRow[]>(`/company/applications${filters}`), [filters]);
  const set = (k: string, v: string) => {
    const next = new URLSearchParams(params);
    if (v) next.set(k, v);
    else next.delete(k);
    setParams(next, { replace: k === 'q' });
  };
  const criteria = Boolean(st || search.trim());
  return (
    <>
      <PageIntro title="Candidatures reçues" text={offerId ? state.data?.[0]?.offerTitle : undefined} />
      <div className="list-filters">
        <label className="field">
          Rechercher une candidature
          <input
            type="search"
            placeholder="Candidat ou offre"
            value={search}
            onChange={(e) => set('q', e.target.value)}
          />
        </label>
        <label className="field">
          État
          <select value={st} onChange={(e) => set('status', e.target.value)}>
            <option value="">Tous les états</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {status('APP', s).label}
              </option>
            ))}
          </select>
        </label>
        {offerId && (
          <Link className="action secondary" to={`/entreprise/candidatures${query({ status: st, q: search })}`}>
            Toutes les offres
          </Link>
        )}
      </div>
      <article className="panel">
        <DataState state={state}>
          {(data) => {
            const rows = data.filter((a) => matches([a.studentName, a.studentNumber, a.offerTitle], search));
            return (
              <>
                <h2 role="status">{plural(rows.length, 'candidature', 'candidatures')}</h2>
                {rows.length > 0 ? (
                  <div className="table-wrap">
                    <table className="table responsive compact">
                      <thead>
                        <tr>
                          <th scope="col">Candidat</th>
                          <th scope="col">État</th>
                          <th scope="col">Prochaine étape</th>
                          <th scope="col">Offre</th>
                        </tr>
                      </thead>
                      <tbody>
                        {rows.map((a) => (
                          <tr key={a.id}>
                            <td>
                              <strong>
                                <Link to={`/entreprise/candidatures/${a.id}${address}`}>{a.studentName}</Link>
                              </strong>
                              <small>
                                {a.programCode} · {a.level}e année
                              </small>
                            </td>
                            <td data-label="État">
                              <Badge kind="APP" value={a.status} />
                            </td>
                            <td data-label="Suite">{nextStep(a)}</td>
                            <td data-label="Offre">
                              {a.offerTitle}
                              <small>{OFFER_TYPES[a.offerType]}</small>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                ) : criteria ? (
                  <Empty
                    action={
                      <button
                        type="button"
                        className="action secondary"
                        onClick={() => setParams(offerId ? { offerId } : {})}
                      >
                        Effacer les critères
                      </button>
                    }
                  >
                    Aucune candidature ne correspond à ces critères.
                  </Empty>
                ) : (
                  <Empty>
                    {offerId
                      ? 'Aucune candidature pour cette offre.'
                      : 'Aucune candidature reçue. Elles apparaissent ici dès qu’un étudiant postule à une offre publiée.'}
                  </Empty>
                )}
              </>
            );
          }}
        </DataState>
      </article>
    </>
  );
}

function nextStep(a: ApplicationRow): string {
  switch (a.status) {
    case 'SOUMISE':
      return 'Examiner le dossier';
    case 'EN_EXAMEN':
      return 'Fixer un entretien';
    case 'ENTRETIEN':
      return a.interviewAt ? `Entretien le ${dateTime(a.interviewAt)}` : 'Entretien';
    case 'ACCEPTEE':
      return `Confirmation de l’étudiant avant le ${dateOf(a.expiresAt)}`;
    case 'EXPIREE':
      return 'Délai de confirmation dépassé : la place est libérée';
    case 'CONFIRMEE':
      return 'Compléter la convention';
    default:
      return '—';
  }
}

/** Fiche d’une candidature : le dossier et ses pièces se lisent avant l’entretien puis la réponse définitive. */
export function CompanyApplicationPage() {
  const { id } = useParams();
  const { search, state: origin } = useLocation();
  const state = useLoad(() => api.get<ApplicationRow>(`/applications/${id}`), [id]);
  const decide = useSubmit();
  const announce = useAnnounce();
  const [reason, setReason] = useState('');
  const [dialog, setDialog] = useState<'accept' | 'reject' | null>(null);
  const close = () => {
    setDialog(null);
    decide.clear();
  };
  const done = (m: string) => () => {
    announce(m);
    close();
    state.reload();
  };

  return (
    <DataState state={state}>
      {(a) => {
        const open = ['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN'].includes(a.status);
        // RG18 : l’acceptation et le refus ne sont possibles qu’après un entretien. Le serveur refuse les autres transitions.
        const toPlan = a.status === 'EN_EXAMEN';
        const interviewed = a.status === 'ENTRETIEN';
        return (
          <>
            <PageIntro
              title={a.studentName}
              back={origin?.back ?? { to: '/entreprise/candidatures' + search, label: 'Candidatures' }}
              scope={`${a.offerTitle} · ${OFFER_TYPES[a.offerType]}`}
              actions={<Badge kind="APP" value={a.status} />}
            />
            <JumpLink to={toPlan ? 'entretien' : 'decision'} className="action secondary mobile-shortcut">
              {toPlan ? 'Fixer un entretien' : open ? 'Aller à la décision' : 'Voir la suite donnée'}
            </JumpLink>
            <div className="split">
              <article className="panel">
                <h2>Dossier du candidat</h2>
                <p className="doc-row">
                  <DocLink id={a.cvDocumentId}>CV</DocLink>
                  <DocLink id={a.letterDocumentId}>Lettre de motivation</DocLink>
                </p>
                <Def
                  items={[
                    ['Filière', `${a.programCode} · ${a.level}e année${a.finalYear ? ' (dernière année)' : ''}`],
                    ['Compétences', a.skills ?? '—'],
                    ['Liens', a.links ?? '—'],
                    ['E-mail', a.studentEmail],
                    ['Numéro', a.studentNumber],
                    ['Reçue le', dateTime(a.submittedAt)],
                    ['Stage', `Du ${civil(a.startDate)} au ${civil(a.endDate)} · ${a.city}`],
                  ]}
                />
                {a.message && (
                  <>
                    <h3 style={{ marginTop: '1rem' }}>Message</h3>
                    <p className="prose">{a.message}</p>
                  </>
                )}
              </article>
              <div className="stack">
                {(toPlan || interviewed) && <InterviewForm key={a.interviewAt} a={a} reload={state.reload} />}
                <article className={`panel ${a.status === 'SOUMISE' || interviewed ? 'focus' : ''}`}>
                  <h2 id="decision" tabIndex={-1}>
                    {open ? 'Décision' : 'Suivi'}
                  </h2>
                  {!dialog && <ErrorSummary error={decide.error} form="decision" />}
                  {a.status === 'SOUMISE' && (
                    <>
                      <p>
                        Après la mise en examen, vous fixez un entretien, puis vous acceptez ou refusez la candidature.
                      </p>
                      <button
                        type="button"
                        className="action"
                        disabled={decide.pending}
                        onClick={() =>
                          void decide.run(
                            () => api.post(`/applications/${a.id}/review`),
                            done('Candidature en examen.'),
                          )
                        }
                      >
                        Mettre en examen
                      </button>
                    </>
                  )}
                  {toPlan && (
                    <p>Vous pourrez accepter ou refuser cette candidature une fois l’entretien fixé (RG18).</p>
                  )}
                  {interviewed && (
                    <>
                      <p>Votre réponse est définitive et communiquée au candidat.</p>
                      <div className="actions">
                        <button type="button" className="action" onClick={() => setDialog('accept')}>
                          Accepter
                        </button>
                        <button type="button" className="action secondary" onClick={() => setDialog('reject')}>
                          Refuser
                        </button>
                      </div>
                    </>
                  )}
                  {a.status === 'ACCEPTEE' && (
                    <p>
                      L’étudiant doit confirmer avant le {dateTime(a.expiresAt)}. Sans réponse, la place est libérée
                      (RG22).
                    </p>
                  )}
                  {a.status === 'CONFIRMEE' && a.agreementId && (
                    <>
                      <p>Stage confirmé : la convention est à compléter.</p>
                      <p className="actions">
                        <Link className="action" to={`/dossiers/${a.agreementId}`}>
                          Compléter la convention
                        </Link>
                      </p>
                    </>
                  )}
                  {a.status === 'REFUSEE' && <p>Refus communiqué au candidat. Motif : {a.rejectionReason}</p>}
                  {a.status === 'RETIREE' && <p>Le candidat a retiré sa candidature.</p>}
                  {a.status === 'EXPIREE' && <p>Le délai de confirmation est dépassé : la place est libérée.</p>}
                  {a.status === 'ANNULEE' && <p>Candidature annulée. Aucune action n’est possible.</p>}
                </article>
              </div>
            </div>
            <ConfirmDialog
              open={dialog === 'accept'}
              title="Accepter la candidature"
              confirmLabel="Accepter"
              pending={decide.pending}
              error={decide.error}
              onClose={close}
              onConfirm={() =>
                void decide.run(
                  () => api.post(`/applications/${a.id}/accept`),
                  done('Candidature acceptée ; une place est réservée.'),
                )
              }
            >
              <p>
                Une place de l’offre est réservée pour {a.studentName}, qui dispose du délai de confirmation fixé par la
                coordination (RG22, RG46) ; la date limite s’affiche après l’acceptation. Si toutes les places sont
                réservées, l’acceptation est refusée (RG20).
              </p>
            </ConfirmDialog>
            <ConfirmDialog
              open={dialog === 'reject'}
              title="Refuser la candidature"
              confirmLabel="Refuser"
              danger
              pending={decide.pending}
              error={decide.error}
              onClose={close}
              onConfirm={() =>
                void decide.run(
                  () => api.post(`/applications/${a.id}/reject`, { reason }),
                  done('Candidature refusée ; le candidat est notifié.'),
                )
              }
            >
              <p style={{ marginBottom: '.75rem' }}>
                {a.studentName} recevra ce motif (RG19). Le refus est définitif pour cette candidature.
              </p>
              <Field form="reject" name="reason" label="Motif du refus" hint="Obligatoire." error={decide.error}>
                {(p) => <textarea {...p} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} />}
              </Field>
            </ConfirmDialog>
          </>
        );
      }}
    </DataState>
  );
}

/** Planification de l’entretien, séparée de la réponse. Les valeurs actuelles sont reprises pour ne rien effacer. */
function InterviewForm({ a, reload }: { a: ApplicationRow; reload: () => void }) {
  const submit = useSubmit();
  const announce = useAnnounce();
  const [v, setV] = useState({
    at: a.interviewAt ? isoToCasablanca(a.interviewAt) : '',
    location: a.interviewLocation ?? '',
    videoLink: a.interviewLink ?? '',
  });
  const set = (k: keyof typeof v) => (e: { target: { value: string } }) => setV({ ...v, [k]: e.target.value });
  return (
    <form
      className="panel"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        void submit.run(
          () =>
            api.post(`/applications/${a.id}/interview`, {
              scheduledAt: v.at ? casablancaToIso(v.at) : null,
              location: v.location || null,
              videoLink: v.videoLink || null,
            }),
          () => {
            announce('Entretien fixé ; le candidat est notifié.');
            reload();
          },
        );
      }}
    >
      <h2 id="entretien" tabIndex={-1}>
        {a.interviewAt ? 'Reprogrammer l’entretien' : 'Fixer un entretien'}
      </h2>
      {a.interviewAt && <p>Actuellement le {dateTime(a.interviewAt)}, heure de Casablanca.</p>}
      <ErrorSummary
        error={submit.error}
        form="app"
        labels={{ scheduledAt: 'Date de l’entretien', location: 'Lieu', videoLink: 'Lien' }}
      />
      <Field form="app" name="scheduledAt" label="Date et heure (Casablanca)" error={submit.error}>
        {(p) => <input {...p} type="datetime-local" value={v.at} onChange={set('at')} />}
      </Field>
      <Field form="app" name="location" label="Lieu" hint="Un lieu ou un lien est nécessaire." error={submit.error}>
        {(p) => <input {...p} value={v.location} onChange={set('location')} />}
      </Field>
      <Field form="app" name="videoLink" label="Lien de visioconférence (https)" error={submit.error}>
        {(p) => <input {...p} type="url" value={v.videoLink} onChange={set('videoLink')} />}
      </Field>
      <div className="actions">
        <button className="action secondary" type="submit" disabled={!v.at || submit.pending}>
          {submit.pending ? 'Enregistrement…' : 'Enregistrer l’entretien'}
        </button>
      </div>
    </form>
  );
}
