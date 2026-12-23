import { useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { api } from '../../api/client';
import type { ApplicationRow, OfferDetail } from '../../api/types';
import {
  Badge,
  ConfirmDialog,
  DataState,
  Empty,
  ErrorSummary,
  Field,
  PageIntro,
  SectionLinks,
} from '../../components/ui';
import { civil, dateOf, plural } from '../../lib/format';
import { useLoad, useSubmit } from '../../lib/hooks';
import { useAnnounce } from '../../session/announce';
import { useMe } from '../../session/session';
import { OfferSummary } from '../student/OfferView';

export function CompanyOfferPage() {
  const { id } = useParams();
  const { search } = useLocation();
  const me = useMe();
  const navigate = useNavigate();
  const announce = useAnnounce();
  const manager = me.company?.manager;
  const state = useLoad(
    () =>
      Promise.all([
        api.get<OfferDetail>(`/company/offers/${id}`),
        manager ? api.get<ApplicationRow[]>(`/company/applications?offerId=${id}`) : [],
      ]),
    [id, manager],
  );
  const submit = useSubmit();
  const [dialog, setDialog] = useState<'close' | 'delete' | null>(null);
  const [pub, setPub] = useState<{ additionalInfo: string; deadline: string } | null>(null);
  const close = () => {
    setDialog(null);
    submit.clear();
  };
  const act = (path: string, message: string, after?: () => void) =>
    void submit.run(
      () => api.post(path),
      () => {
        announce(message);
        setDialog(null);
        if (after) after();
        else state.reload();
      },
    );

  return (
    <DataState state={state}>
      {([o, apps]) => {
        const draft = ['BROUILLON', 'REFUSEE'].includes(o.status);
        const received = manager && (apps.length > 0 || ['PUBLIEE', 'CLOTUREE'].includes(o.status));
        const manage = draft ? 'Soumettre l’offre' : 'Gérer l’offre';
        return (
          <>
            <PageIntro
              title={o.title}
              back={{ to: '/entreprise/offres' + search, label: 'Mes offres' }}
              scope={`Espace entreprise · ${o.companyName}`}
              text={`${plural(o.reserved, 'place réservée', 'places réservées')} sur ${o.places} · candidatures jusqu’au ${civil(o.deadline)}`}
              actions={<Badge kind="OFFER" value={o.status} />}
            />
            {o.yearArchived && <p className="warning">Année archivée : consultation seule.</p>}
            <SectionLinks
              label="Rubriques de l’offre"
              items={[
                ...(received ? [['candidatures', `Candidatures (${apps.length})`] as [string, string]] : []),
                ['description', 'Description'],
                ...(manager && !o.yearArchived ? [['gestion', manage] as [string, string]] : []),
              ]}
            />
            <div className="split">
              <div className="stack">
                {received && (
                  <article className="panel">
                    <h2 id="candidatures" tabIndex={-1}>
                      Candidatures ({apps.length})
                    </h2>
                    {apps.length === 0 ? (
                      <Empty>Aucune candidature pour cette offre.</Empty>
                    ) : (
                      <div className="table-wrap">
                        <table className="table responsive">
                          <thead>
                            <tr>
                              <th scope="col">Candidature</th>
                              <th scope="col">État</th>
                              <th scope="col">Reçue le</th>
                            </tr>
                          </thead>
                          <tbody>
                            {apps.map((a) => (
                              <tr key={a.id}>
                                <td>
                                  <strong>
                                    <Link
                                      to={`/entreprise/candidatures/${a.id}?offerId=${o.id}`}
                                      state={{ back: { to: `/entreprise/offres/${o.id}${search}`, label: o.title } }}
                                    >
                                      {a.studentName}
                                    </Link>
                                  </strong>
                                  <small>
                                    {a.programCode} · {a.level}e année
                                  </small>
                                </td>
                                <td data-label="État">
                                  <Badge kind="APP" value={a.status} />
                                </td>
                                <td data-label="Reçue le">{dateOf(a.submittedAt)}</td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </article>
                )}
                <OfferSummary o={o} />
              </div>
              <div className="dossier-aside stack">
                {manager && !o.yearArchived && (
                  <article className={`panel ${draft ? 'focus' : ''}`}>
                    {!dialog && (
                      <ErrorSummary
                        error={submit.error}
                        form="pub"
                        labels={{ deadline: 'Date limite', additionalInfo: 'Informations' }}
                      />
                    )}
                    {draft && (
                      <>
                        <h2 id="gestion" tabIndex={-1}>
                          {o.status === 'REFUSEE' ? 'Corriger et resoumettre' : 'Soumettre l’offre'}
                        </h2>
                        {o.refusalReason && <p>Motif du refus : {o.refusalReason}</p>}
                        <p>
                          Seule votre entreprise voit ce brouillon. Après votre envoi, la coordination de chaque filière
                          ciblée valide l’offre, qui est alors publiée au catalogue.
                        </p>
                        <div className="actions">
                          <Link className="action secondary" to={`/entreprise/offres/${o.id}/modifier`}>
                            Modifier
                          </Link>
                          <button
                            type="button"
                            className="action"
                            disabled={submit.pending || me.company?.status !== 'VALIDEE'}
                            aria-describedby={me.company?.status !== 'VALIDEE' ? 'soumission-attente' : undefined}
                            onClick={() => act(`/company/offers/${o.id}/submit`, 'Offre soumise à la coordination.')}
                          >
                            Soumettre
                          </button>
                        </div>
                        {me.company?.status !== 'VALIDEE' && (
                          <p className="muted" id="soumission-attente">
                            Soumission possible après validation de l’entreprise.
                          </p>
                        )}
                      </>
                    )}
                    {o.status === 'EN_ATTENTE' && (
                      <>
                        <h2 className="small" id="gestion" tabIndex={-1}>
                          En validation
                        </h2>
                        <p className="muted">
                          La coordination examine l’offre (tour {o.reviewRound}). Vous serez notifié de sa réponse ;
                          l’offre n’est pas encore visible des étudiants.
                        </p>
                      </>
                    )}
                    {o.status === 'PUBLIEE' && (
                      <>
                        <h2 className="small" id="gestion" tabIndex={-1}>
                          Offre publiée
                        </h2>
                        <p className="muted">Seuls les compléments et la date limite restent modifiables (RG12).</p>
                        {pub ? (
                          <form
                            onSubmit={(e) => {
                              e.preventDefault();
                              void submit.run(
                                () => api.put(`/company/offers/${o.id}/published`, pub),
                                () => {
                                  announce('Offre mise à jour.');
                                  setPub(null);
                                  state.reload();
                                },
                              );
                            }}
                          >
                            <Field form="pub" name="deadline" label="Date limite" error={submit.error}>
                              {(p) => (
                                <input
                                  {...p}
                                  type="date"
                                  value={pub.deadline}
                                  onChange={(e) => setPub({ ...pub, deadline: e.target.value })}
                                />
                              )}
                            </Field>
                            <Field
                              form="pub"
                              name="additionalInfo"
                              label="Informations complémentaires"
                              error={submit.error}
                            >
                              {(p) => (
                                <textarea
                                  {...p}
                                  value={pub.additionalInfo}
                                  onChange={(e) => setPub({ ...pub, additionalInfo: e.target.value })}
                                />
                              )}
                            </Field>
                            <div className="actions">
                              <button className="action" type="submit" disabled={submit.pending}>
                                Enregistrer
                              </button>
                              <button
                                className="action secondary"
                                type="button"
                                onClick={() => {
                                  setPub(null);
                                  submit.clear();
                                }}
                              >
                                Annuler
                              </button>
                            </div>
                          </form>
                        ) : (
                          <div className="actions">
                            <button
                              type="button"
                              className="action secondary"
                              onClick={() => setPub({ additionalInfo: o.additionalInfo ?? '', deadline: o.deadline })}
                            >
                              Compléter
                            </button>
                            <button type="button" className="action secondary" onClick={() => setDialog('close')}>
                              Clôturer
                            </button>
                          </div>
                        )}
                      </>
                    )}
                    {o.status === 'CLOTUREE' && (
                      <>
                        <h2 className="small" id="gestion" tabIndex={-1}>
                          Offre clôturée
                        </h2>
                        <p className="muted">
                          {o.closedReason ? `${o.closedReason}. ` : ''}L’offre n’accepte plus de candidature.
                        </p>
                      </>
                    )}
                    {o.status !== 'EN_ATTENTE' && o.status !== 'CLOTUREE' && (
                      <div className="separate">
                        <p className={draft ? '' : 'muted'}>
                          {apps.length > 0
                            ? 'Cette offre a reçu des candidatures : la suppression la clôture et la conserve (RG14).'
                            : 'Sans candidature, la suppression est définitive.'}
                        </p>
                        <button type="button" className="action danger-ghost small" onClick={() => setDialog('delete')}>
                          Supprimer l’offre
                        </button>
                      </div>
                    )}
                  </article>
                )}
                {o.reviews.length > 0 && (
                  <article className="panel">
                    <h2 className="small">Décisions de la coordination</h2>
                    {o.reviews.map((r) => (
                      <div className="item" key={r.program + r.round + r.decidedAt}>
                        <p>
                          <strong>{r.program}</strong> · tour {r.round} ·{' '}
                          {r.decision === 'APPROUVEE' ? 'approuvée' : 'refusée'} le {dateOf(r.decidedAt)}
                        </p>
                        {r.reason && <p>{r.reason}</p>}
                      </div>
                    ))}
                  </article>
                )}
              </div>
            </div>
            <ConfirmDialog
              open={dialog === 'close'}
              title="Clôturer l’offre"
              confirmLabel="Clôturer"
              pending={submit.pending}
              error={submit.error}
              onClose={close}
              onConfirm={() => act(`/company/offers/${o.id}/close`, 'Offre clôturée.')}
            >
              <p>L’offre disparaît du catalogue. Les candidatures déjà reçues restent consultables et traitables.</p>
            </ConfirmDialog>
            <ConfirmDialog
              open={dialog === 'delete'}
              title="Supprimer l’offre"
              confirmLabel="Supprimer"
              danger
              pending={submit.pending}
              error={submit.error}
              onClose={close}
              onConfirm={() =>
                void submit.run(
                  () => api.del<{ result: string }>(`/company/offers/${o.id}`),
                  (r) => {
                    setDialog(null);
                    if (r && Object.values(r).includes('CLOTUREE')) {
                      announce('L’offre avait reçu des candidatures : elle a été clôturée (RG14).');
                      state.reload();
                    } else {
                      announce('Offre supprimée.');
                      navigate('/entreprise/offres');
                    }
                  },
                )
              }
            >
              <p>
                {apps.length > 0
                  ? 'Cette offre a reçu des candidatures : elle sera clôturée et conservée (RG14).'
                  : 'L’offre sera définitivement supprimée.'}
              </p>
            </ConfirmDialog>
          </>
        );
      }}
    </DataState>
  );
}
