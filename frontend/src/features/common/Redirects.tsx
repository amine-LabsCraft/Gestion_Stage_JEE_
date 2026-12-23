import { Link, Navigate } from 'react-router-dom';
import { api } from '../../api/client';
import type { StudentDashboard } from '../../api/types';
import { DataState, Empty, PageIntro } from '../../components/ui';
import { useLoad } from '../../lib/hooks';

/** Liens courts des notifications étudiant (/etudiant/convention, /suivi, /soutenance) vers le dossier concerné. */
export function StudentShortcut({ target }: { target: 'agreement' | 'tracking' | 'defense' }) {
  const state = useLoad(() => api.get<StudentDashboard>('/me/dashboard'), []);
  return (
    <DataState state={state}>
      {(d) => {
        // Anciennes notifications à lien court : le stage prioritaire, ou le premier stage ayant une soutenance (D05).
        const id =
          target !== 'defense'
            ? d.agreementId
            : (d.defenseId ?? d.internships?.find((i) => i.defenseId != null)?.defenseId ?? null);
        if (id) return <Navigate replace to={target !== 'defense' ? `/dossiers/${id}` : `/soutenances/${id}`} />;
        const title = { agreement: 'Convention', tracking: 'Suivi de stage', defense: 'Soutenance' }[target];
        return (
          <>
            <PageIntro title={title} />
            <div className="panel">
              <Empty
                action={
                  <Link to="/etudiant" className="action secondary">
                    Revenir à mon dossier
                  </Link>
                }
              >
                {target === 'defense' ? 'Aucune soutenance planifiée.' : 'Aucune convention pour le moment.'} Consultez
                votre dossier pour suivre les prochaines étapes.
              </Empty>
            </div>
          </>
        );
      }}
    </DataState>
  );
}

export function NotFoundPage() {
  return (
    <>
      <PageIntro
        title="Page introuvable"
        text="Cette adresse ne correspond à aucun écran accessible avec votre compte."
      />
      <a className="action secondary" href="/">
        Revenir à l’accueil
      </a>
    </>
  );
}
