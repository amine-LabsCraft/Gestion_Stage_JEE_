import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../../api/client';
import type { ApplicationRow, Confirmation } from '../../api/types';
import { Badge, ConfirmDialog, DataState, DocLink, Empty, PageIntro } from '../../components/ui';
import { civil, dateOf, dateTime, plural } from '../../lib/format';
import { OFFER_TYPES } from '../../lib/labels';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';

/** Suivi des candidatures, retrait et confirmation avec résumé des annulations (F3.2, F3.5, F3.6). */
export function StudentApplicationsPage() {
  const state = useLoad(() => api.get<ApplicationRow[]>('/me/applications'), []);
  const submit = useSubmit();
  const announce = useAnnounce();
  const navigate = useNavigate();
  const [confirming, setConfirming] = useState<ApplicationRow | null>(null);
  const [withdrawing, setWithdrawing] = useState<ApplicationRow | null>(null);

  const close = () => {
    setConfirming(null);
    setWithdrawing(null);
    submit.clear();
  };
  const confirm = () =>
    confirming &&
    void submit.run(
      () => api.post<Confirmation>(`/applications/${confirming.id}/confirm`),
      (r) => {
        close();
        announce(
          r.alreadyConfirmed
            ? 'Ce stage était déjà confirmé.'
            : `Stage confirmé. ${plural(r.cancelledApplicationIds.length, 'autre proposition annulée', 'autres propositions annulées')}.`,
        );
        navigate(`/dossiers/${r.agreementId}`);
      },
    );
  const withdraw = () =>
    withdrawing &&
    void submit.run(
      () => api.post(`/applications/${withdrawing.id}/withdraw`),
      () => {
        close();
        announce('Candidature retirée.');
        state.reload();
      },
    );

  return (
    <>
      <PageIntro
        title="Mes candidatures"
        scope="Espace étudiant"
        text="État de chaque candidature, entretiens et propositions à confirmer."
      />
      <DataState state={state}>
        {(apps) => {
          const accepted = apps
            .filter((a) => a.status === 'ACCEPTEE')
            .sort((a, b) => (a.expiresAt ?? '').localeCompare(b.expiresAt ?? '') || a.id - b.id);
          const others = confirming ? accepted.filter((a) => a.id !== confirming.id) : [];
          return (
            <>
              {accepted.length > 0 && (
                <article className="panel comparison">
                  <h2>
                    {accepted.length > 1 ? `${accepted.length} propositions à confirmer` : 'Proposition à confirmer'}
                  </h2>
                  <div className="comparison-grid">
                    {accepted.map((a) => (
                      <div key={a.id} className="proposal">
                        <p className="deadline">Échéance le {dateTime(a.expiresAt)}</p>
                        <h3 id={`proposition-${a.id}`}>{a.offerTitle}</h3>
                        <p>
                          {a.companyName} · {OFFER_TYPES[a.offerType]}
                        </p>
                        <p className="muted">
                          Du {civil(a.startDate)} au {civil(a.endDate)} · {a.city}
                        </p>
                        {a.canConfirm ? (
                          <button
                            type="button"
                            className="action"
                            aria-describedby={`proposition-${a.id}`}
                            onClick={() => setConfirming(a)}
                          >
                            Confirmer ce stage
                          </button>
                        ) : (
                          <p className="notice" role="note">
                            {a.confirmBlockedReason ?? 'Confirmation indisponible.'}
                          </p>
                        )}
                      </div>
                    ))}
                  </div>
                </article>
              )}
              <article className="panel">
                <h2>{plural(apps.length, 'candidature', 'candidatures')}</h2>
                {apps.length === 0 ? (
                  <Empty
                    action={
                      <Link className="action secondary" to="/offres">
                        Consulter les offres
                      </Link>
                    }
                  >
                    Vous n’avez encore envoyé aucune candidature.
                  </Empty>
                ) : (
                  <div className="table-wrap">
                    <table className="table responsive">
                      <thead>
                        <tr>
                          <th scope="col">Offre</th>
                          <th scope="col">État</th>
                          <th scope="col">Suite</th>
                          <th scope="col">Pièces</th>
                          <th scope="col">
                            <span className="visually-hidden">Actions</span>
                          </th>
                        </tr>
                      </thead>
                      <tbody>
                        {apps.map((a) => (
                          <tr key={a.id}>
                            <td>
                              <strong>
                                <Link
                                  id={`candidature-${a.id}`}
                                  to={`/offres/${a.offerId}`}
                                  state={{ back: { to: '/etudiant/candidatures', label: 'Mes candidatures' } }}
                                >
                                  {a.offerTitle}
                                </Link>
                              </strong>
                              <small>
                                {a.companyName} · {OFFER_TYPES[a.offerType]} · envoyée le {dateOf(a.submittedAt)}
                              </small>
                            </td>
                            <td data-label="État">
                              <Badge kind="APP" value={a.status} />
                            </td>
                            <td data-label="Suite">
                              {a.status === 'ENTRETIEN' && a.interviewAt && (
                                <>
                                  Entretien le {dateTime(a.interviewAt)}
                                  <small>
                                    {a.interviewLocation ?? ''}{' '}
                                    {a.interviewLink && (
                                      <a
                                        className="action secondary small"
                                        href={a.interviewLink}
                                        rel="noreferrer"
                                        target="_blank"
                                      >
                                        Lien de visioconférence
                                      </a>
                                    )}
                                  </small>
                                </>
                              )}
                              {a.status === 'ACCEPTEE' && <>À confirmer avant le {dateTime(a.expiresAt)}</>}
                              {a.status === 'REFUSEE' && <>Motif : {a.rejectionReason}</>}
                              {a.status === 'CONFIRMEE' && a.agreementId && (
                                <Link className="action secondary small" to={`/dossiers/${a.agreementId}`}>
                                  Ouvrir la convention
                                </Link>
                              )}
                              {['SOUMISE', 'EN_EXAMEN'].includes(a.status) && 'En attente de l’entreprise'}
                              {a.status === 'EXPIREE' && 'Délai de confirmation dépassé'}
                              {a.status === 'ANNULEE' && 'Annulée après la confirmation d’un autre stage'}
                              {a.status === 'RETIREE' && 'Retirée par vous'}
                            </td>
                            <td data-label="Pièces">
                              <span className="doc-row">
                                <DocLink id={a.cvDocumentId} describedBy={`candidature-${a.id}`}>
                                  CV
                                </DocLink>
                                <DocLink id={a.letterDocumentId} describedBy={`candidature-${a.id}`}>
                                  Lettre
                                </DocLink>
                              </span>
                            </td>
                            <td>
                              {['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN'].includes(a.status) && (
                                <button
                                  type="button"
                                  className="action secondary small"
                                  aria-describedby={`candidature-${a.id}`}
                                  onClick={() => setWithdrawing(a)}
                                >
                                  Retirer
                                </button>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </article>
              <ConfirmDialog
                open={confirming != null}
                title="Confirmer ce stage"
                confirmLabel="Confirmer définitivement"
                pending={submit.pending}
                error={submit.error}
                onConfirm={confirm}
                onClose={close}
              >
                <p>
                  Vous confirmez <strong>{confirming?.offerTitle}</strong> chez {confirming?.companyName}. Votre place
                  est réservée et l’entreprise prépare la convention.
                </p>
                {confirming?.expiresAt && (
                  <p style={{ marginTop: '.6rem' }}>À confirmer avant le {dateTime(confirming.expiresAt)}.</p>
                )}
                {others.length > 0 ? (
                  <>
                    <p style={{ marginTop: '.6rem' }}>Ces propositions acceptées seront annulées :</p>
                    <ul>
                      {others.map((o) => (
                        <li key={o.id}>
                          {o.offerTitle} · {o.companyName}
                        </li>
                      ))}
                    </ul>
                  </>
                ) : (
                  <p style={{ marginTop: '.6rem' }}>Aucune autre proposition acceptée n’est concernée.</p>
                )}
                <p className="muted" style={{ marginTop: '.6rem' }}>
                  Cette confirmation ne peut pas être annulée depuis l’application.
                </p>
              </ConfirmDialog>
              <ConfirmDialog
                open={withdrawing != null}
                title="Retirer cette candidature"
                confirmLabel="Retirer la candidature"
                danger
                pending={submit.pending}
                error={submit.error}
                onConfirm={withdraw}
                onClose={close}
              >
                <p>
                  La candidature à <strong>{withdrawing?.offerTitle}</strong> sera retirée. Vous ne pourrez pas
                  recandidater à cette offre (RG15).
                </p>
              </ConfirmDialog>
            </>
          );
        }}
      </DataState>
    </>
  );
}
