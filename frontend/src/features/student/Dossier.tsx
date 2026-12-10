import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import type { ApplicationRow, StudentDashboard } from '../../api/types';
import { Badge, DataState, Empty, PageIntro } from '../../components/ui';
import { civil, civilShort, dateOf, dateTime, grade, hour, plural } from '../../lib/format';
import { MENTIONS } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

interface Step { title: string; text: string }
type StepState = 'done' | 'current' | 'todo';

/**
 * Frise du dossier : une seule étape courante, déduite de l’avancement le plus récent (DESIGN.md). Le quota RG17 et les
 * propositions à confirmer viennent du serveur, avec leurs échéances réelles.
 */
function timeline(d: StudentDashboard, apps: ApplicationRow[]): { steps: Step[]; current: number } {
  const proposals = d.proposals;
  const confirmed = apps.find((a) => a.status === 'CONFIRMEE');
  const interview = apps.find((a) => a.status === 'ENTRETIEN');
  const agr = d.agreementStatus;
  const signed = agr === 'SIGNEE';
  const pfe = !confirmed || confirmed.offerType === 'PFE';
  const soonest = proposals[0];
  const steps: Step[] = [
    {
      title: 'Candidatures',
      text: `${plural(d.activeApplications, 'candidature active', 'candidatures actives')} sur ${d.maxActiveApplications} autorisées.`
        + (d.activeApplications === 0 && !confirmed ? ' Consultez le catalogue pour postuler.' : ''),
    },
    {
      title: 'Entretien',
      text: interview?.interviewAt ? `${dateTime(interview.interviewAt)} · ${interview.companyName}`
        : proposals.length || confirmed ? 'Entretien passé : l’entreprise a retenu votre candidature.' : 'L’entreprise fixe un entretien si votre dossier est retenu.',
    },
    {
      title: confirmed ? 'Stage confirmé' : 'Proposition à confirmer',
      text: confirmed ? `${confirmed.offerTitle} · ${confirmed.companyName}`
        : soonest ? `${plural(proposals.length, 'proposition à confirmer', 'propositions à confirmer')}, la première avant le ${dateTime(soonest.expiresAt)}.`
        : `Une proposition acceptée par l’entreprise se confirme dans un délai de ${plural(d.confirmationDays, 'jour', 'jours')}.`,
    },
    {
      title: 'Convention',
      text: !agr ? 'L’entreprise renseigne la convention après votre confirmation.'
        : agr === 'BROUILLON' || agr === 'REFUSEE' ? 'L’entreprise complète la convention (tuteur, sujet, missions).'
        : agr === 'A_VALIDER' ? 'La coordination vérifie la convention.'
        : agr === 'VALIDEE' ? `Convention ${d.agreementReference ?? ''} validée : signature à déposer par l’entreprise avant le ${civil(d.startDate)}.`
        : agr === 'SIGNEE' ? `Convention ${d.agreementReference ?? ''} signée.` : 'Convention annulée.',
    },
    {
      title: 'Suivi du stage',
      text: signed ? `Du ${civil(d.startDate)} au ${civil(d.endDate)} · ${plural(d.reportsCount, 'rapport déposé', 'rapports déposés')} · encadrant : ${d.supervisorName ?? 'à affecter'}`
        : 'Les échéances de rapports s’affichent après signature.',
    },
  ];
  if (pfe) {
    steps.push({
      title: 'Soutenance et résultat',
      text: d.finalGrade != null ? `Note finale ${grade(d.finalGrade)} / 20 · ${MENTIONS[d.mention ?? ''] ?? d.mention}`
        : d.defenseAt ? `Soutenance le ${dateOf(d.defenseAt)} à ${hour(d.defenseAt)}.`
        : d.finalReport ? 'Rapport final déposé : la coordination planifie la soutenance.' : 'Déposez le rapport final pour permettre la planification.',
    });
  }
  // Étape courante : la plus avancée atteinte ; les précédentes sont terminées.
  const current = d.finalGrade != null ? steps.length
    : signed ? (pfe && (d.finalReport || d.defenseId) ? 5 : 4)
    : agr || confirmed ? 3
    : proposals.length ? 2
    : interview ? 1
    : 0;
  return { steps, current };
}

const stateOf = (i: number, current: number): StepState => (i < current ? 'done' : i === current ? 'current' : 'todo');

export function DossierPage() {
  const me = useMe();
  const state = useLoad(() => Promise.all([api.get<StudentDashboard>('/me/dashboard'), api.get<ApplicationRow[]>('/me/applications')]), []);
  const s = me.student;
  return (
    <>
      <PageIntro title="Mon dossier de stage" scope={`Espace étudiant · Année ${me.currentYear?.label ?? ''}`}
        text={`${me.fullName} · ${s?.programLabel ?? ''} · ${s?.level ?? ''}e année`}
        actions={<Link className="action secondary" to="/offres">Consulter les offres</Link>} />
      <DataState state={state}>
        {([d, apps]) => {
          const next = d.deadlines[0];
          const inProgress = apps.filter((a) => ['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN'].includes(a.status));
          const { steps, current } = timeline(d, apps);
          const choosing = next?.kind === 'CONFIRMATION' && d.proposals.length > 1;
          return (
            <div className="split">
              <article className="panel">
                <h2>Parcours {apps.some((a) => a.offerType === 'PFE') || s?.finalYear ? 'PFE' : 'de stage'}</h2>
                <ol className="timeline">
                  {steps.map((st, i) => {
                    const state = stateOf(i, current);
                    return (
                      <li key={st.title} className={state === 'todo' ? '' : state} aria-current={state === 'current' ? 'step' : undefined}>
                        <strong>{st.title}</strong>
                        <span className="state">{state === 'done' ? 'Terminé' : state === 'current' ? 'En cours' : 'À venir'}</span>
                        <p>{st.text}</p>
                      </li>
                    );
                  })}
                </ol>
                {d.agreementId && <p className="actions"><Link className="action secondary" to={`/dossiers/${d.agreementId}`}>Ouvrir la convention et le suivi</Link>
                  {d.defenseId && <Link className="action secondary" to={`/soutenances/${d.defenseId}`}>Voir la soutenance</Link>}</p>}
              </article>
              <div className="dossier-aside stack">
                <article className="panel focus">
                  <h2>{next ? 'Prochaine échéance' : 'Aucune action requise'}</h2>
                  {next ? (
                    <>
                      <p className="deadline">{next.at ? `Le ${dateTime(next.at)}` : `Le ${civil(next.date)}`}</p>
                      {choosing ? (
                        <>
                          <p>{plural(d.proposals.length, 'proposition à confirmer', 'propositions à confirmer')} : choisissez-en une seule, les autres seront annulées.</p>
                          <ul className="choices" aria-label="Propositions à confirmer">
                            {d.proposals.map((p) => (
                              <li key={p.applicationId}>
                                <strong>{p.offerTitle}</strong>
                                <span>{p.companyName} · {p.city}</span>
                                <span>À confirmer avant le {dateTime(p.expiresAt)}</span>
                              </li>
                            ))}
                          </ul>
                          <Link className="action" to="/etudiant/candidatures">Comparer mes propositions</Link>
                        </>
                      ) : (
                        <>
                          <p>{next.label}</p>
                          {next.link && <Link className="action" to={next.link}>{next.kind === 'CONFIRMATION' ? 'Confirmer ma proposition' : 'Agir sur le dossier'}</Link>}
                        </>
                      )}
                    </>
                  ) : <p>Votre dossier ne demande aucune action pour le moment. Les nouvelles étapes vous seront notifiées.</p>}
                  {d.deadlines.length > 1 && (
                    <details className="decision-details">
                      <summary>Autres échéances ({d.deadlines.length - 1})</summary>
                      <ul>{d.deadlines.slice(1).map((x) => <li key={x.kind + x.label}>{x.label} · {x.at ? dateTime(x.at) : civilShort(x.date)}</li>)}</ul>
                    </details>
                  )}
                </article>
                <article className="panel">
                  <h2>Candidatures en cours</h2>
                  {inProgress.length === 0 ? <Empty action={<Link className="action secondary" to="/offres">Voir les offres</Link>}>Aucune candidature en cours.</Empty>
                    : inProgress.map((a) => (
                      <div className="item" key={a.id}>
                        <h3>{a.companyName}</h3>
                        <p>{a.offerTitle}</p>
                        <Badge kind="APP" value={a.status} />
                        {a.status === 'ENTRETIEN' && a.interviewAt && <p>Entretien le {dateTime(a.interviewAt)}</p>}
                      </div>
                    ))}
                  <p className="actions"><Link className="more" to="/etudiant/candidatures">Toutes mes candidatures</Link></p>
                </article>
              </div>
            </div>
          );
        }}
      </DataState>
    </>
  );
}
