import { BriefcaseBusiness, CalendarClock, Check, Clock3 } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import type { ApplicationRow, StudentDashboard } from '../../api/types';
import { Badge, DataState, Empty, PageIntro } from '../../components/ui';
import { civil, dateOf, dateTime, grade, hour, plural } from '../../lib/format';
import { MENTIONS, OFFER_TYPES } from '../../lib/labels';
import { useLoad } from '../../lib/hooks';
import { useMe } from '../../session/session';

interface Step { title: string; text: string }
type StepState = 'done' | 'current' | 'todo';

/**
 * Frise du dossier : une seule étape courante, déduite de l’avancement le plus récent (DESIGN.md). Le quota RG17 et les
 * propositions à confirmer viennent du serveur, avec leurs échéances réelles.
 */
function timeline(d: StudentDashboard, apps: ApplicationRow[], finalYear: boolean): { steps: Step[]; current: number; pfe: boolean } {
  const proposals = d.proposals;
  const confirmed = apps.find((a) => a.status === 'CONFIRMEE' && a.agreementId === d.agreementId)
    ?? apps.find((a) => a.status === 'CONFIRMEE');
  const interview = apps.find((a) => a.status === 'ENTRETIEN');
  const agr = d.agreementStatus;
  const signed = agr === 'SIGNEE';
  const primary = d.internships?.find((i) => i.agreementId === d.agreementId);
  const pfe = primary ? primary.offerType === 'PFE' : confirmed ? confirmed.offerType === 'PFE' : finalYear;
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
        : proposals.length || confirmed ? 'L’entreprise a retenu votre candidature.' : 'L’entreprise fixe un entretien si votre dossier est retenu.',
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
  } else {
    steps.push({
      title: 'Résultat',
      text: d.finalGrade != null
        ? `Note du tuteur ${grade(d.finalGrade)} / 20 · ${MENTIONS[d.mention ?? ''] ?? d.mention} · ${d.admitted ? 'Admis' : 'Non admis'}`
        : 'Hors PFE, le résultat est l’évaluation du tuteur, saisie après la fin du stage.',
    });
  }
  // Étape courante : la plus avancée atteinte ; les précédentes sont terminées.
  const current = d.finalGrade != null ? steps.length
    : signed ? (pfe && (d.finalReport || d.defenseId) ? 5 : 4)
    : agr || confirmed ? 3
    : proposals.length ? 2
    : interview ? 1
    : 0;
  return { steps, current, pfe };
}

const stateOf = (i: number, current: number): StepState => (i < current ? 'done' : i === current ? 'current' : 'todo');

const DEADLINE_ACTIONS: Record<string, string> = {
  CONFIRMATION: 'Confirmer ma proposition',
  ENTRETIEN: 'Voir mon entretien',
  CONVENTION: 'Voir ma convention',
  SOUTENANCE: 'Voir ma soutenance',
  RAPPORT: 'Déposer mon rapport',
  RAPPORT_FINAL: 'Déposer le rapport final',
};

function NextAction({ dossier, firstVisit }: { dossier: StudentDashboard; firstVisit: boolean }) {
  const { deadlines, proposals } = dossier;
  const next = deadlines[0];
  if (!next && firstVisit) {
    return (
      <article className="panel focus next-action">
        <div className="next-summary">
          <h2>Trouvez votre stage</h2>
          <p>Explorez les offres de votre filière. Préparez un CV et une lettre de motivation au format PDF pour postuler.</p>
          <Link className="action" to="/offres">Explorer les offres</Link>
        </div>
      </article>
    );
  }
  if (!next) {
    return (
      <article className="panel next-idle">
        <Clock3 size={24} aria-hidden />
        <div><h2>Aucune action requise</h2><p>Vous recevrez une notification à la prochaine étape.</p></div>
      </article>
    );
  }
  const choosing = next.kind === 'CONFIRMATION' && proposals.length > 1;
  const later = deadlines.slice(1).filter((event) => !choosing || event.kind !== 'CONFIRMATION');
  return (
    <article className="panel focus next-action">
      <div className="next-summary">
        <p className="deadline"><CalendarClock size={18} aria-hidden />
          {next.kind === 'CONFIRMATION' ? 'Avant le ' : 'Le '}{next.at ? dateTime(next.at) : civil(next.date)}
        </p>
        <h2>{choosing ? `${proposals.length} propositions à confirmer` : next.label}</h2>
        {choosing && <p>Choisissez un stage. Les autres propositions seront annulées.</p>}
        {choosing ? <Link className="action" to="/etudiant/candidatures">Comparer mes propositions</Link>
          : next.link && <Link className="action" to={next.link}>{DEADLINE_ACTIONS[next.kind] ?? 'Ouvrir le dossier'}</Link>}
      </div>
      {choosing && (
        <ul className="choices" aria-label="Propositions à confirmer">
          {proposals.map((proposal) => (
            <li key={proposal.applicationId}>
              <strong>{proposal.offerTitle}</strong>
              <span>{proposal.companyName} · {proposal.city}</span>
              <span>À confirmer avant le {dateTime(proposal.expiresAt)}</span>
            </li>
          ))}
        </ul>
      )}
      {later.length > 0 && (
        <details className="decision-details">
          <summary>Autres échéances ({later.length})</summary>
          <ul>{later.map((event) => (
            <li key={event.kind + event.label}>{event.label} · {event.at ? dateTime(event.at) : civil(event.date)}</li>
          ))}</ul>
        </details>
      )}
    </article>
  );
}

export function DossierPage() {
  const me = useMe();
  const state = useLoad(() => Promise.all([api.get<StudentDashboard>('/me/dashboard'), api.get<ApplicationRow[]>('/me/applications')]), []);
  const s = me.student;
  const [dashboard, history] = state.data ?? [];
  const apps = history?.filter((app) => app.yearLabel === dashboard?.yearLabel) ?? [];
  const firstVisit = apps.length === 0 && !dashboard?.agreementId;
  return (
    <>
      <PageIntro title="Mon dossier de stage"
        text={[me.fullName, s?.programLabel, s && `${s.level}e année`].filter(Boolean).join(' · ')}
        actions={dashboard && !firstVisit && <Link className="action secondary" to="/offres"><BriefcaseBusiness size={18} aria-hidden />Consulter les offres</Link>} />
      <DataState state={state}>
        {([d]) => {
          const inProgress = apps.filter((a) => ['SOUMISE', 'EN_EXAMEN', 'ENTRETIEN'].includes(a.status));
          const { steps, current, pfe } = timeline(d, apps, !!s?.finalYear);
          return (
            <div className="student-home">
              <NextAction dossier={d} firstVisit={firstVisit} />
              <article className="panel">
                <h2>Parcours {pfe ? 'PFE' : 'de stage'}</h2>
                <ol className="timeline">
                  {steps.map((st, i) => {
                    const state = stateOf(i, current);
                    return (
                      <li key={st.title} className={state === 'todo' ? '' : state} aria-current={state === 'current' ? 'step' : undefined}>
                        <span className="step-dot" aria-hidden>{state === 'done' && <Check size={13} strokeWidth={3} />}</span>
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
              {(d.internships?.length ?? 0) > 1 && (
                <article className="panel">
                  <h2>Mes stages de l’année</h2>
                  {d.internships.map((i) => (
                    <div className="item" key={i.agreementId}>
                      <div className="item-head"><h3>{OFFER_TYPES[i.offerType] ?? i.offerType} · {i.companyName}</h3><Badge kind="AGR" value={i.status} /></div>
                      <p>Du {civil(i.startDate)} au {civil(i.endDate)}{i.reference ? ` · ${i.reference}` : ''}</p>
                      {i.finalGrade != null && <p>Note finale {grade(i.finalGrade)} / 20 · {MENTIONS[i.mention ?? ''] ?? i.mention} · {i.admitted ? 'Admis' : 'Non admis'}</p>}
                      {i.deadlines[0] && <p className="muted">Prochaine échéance : {i.deadlines[0].label}</p>}
                      <p className="actions"><Link className="action secondary small" to={`/dossiers/${i.agreementId}`}>Ouvrir ce dossier</Link>
                        {i.defenseId && <Link className="action secondary small" to={`/soutenances/${i.defenseId}`}>Voir la soutenance</Link>}</p>
                    </div>
                  ))}
                </article>
              )}
              <article className="panel active-applications">
                <h2>Candidatures en cours</h2>
                {inProgress.length === 0 ? <Empty>Aucune candidature en cours.</Empty>
                  : inProgress.map((a) => (
                    <div className="item" key={a.id}>
                      <div className="item-head"><h3>{a.companyName}</h3><Badge kind="APP" value={a.status} /></div>
                      <p><Link to={`/offres/${a.offerId}`} state={{ back: { to: '/etudiant', label: 'Mon dossier' } }}>{a.offerTitle}</Link></p>
                      {a.status === 'ENTRETIEN' && a.interviewAt && <p>Entretien le {dateTime(a.interviewAt)}</p>}
                    </div>
                  ))}
                <Link className="more" to="/etudiant/candidatures">Toutes mes candidatures</Link>
              </article>
            </div>
          );
        }}
      </DataState>
    </>
  );
}
