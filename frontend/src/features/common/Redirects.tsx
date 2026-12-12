import { Navigate } from 'react-router-dom';
import { api } from '../../api/client';
import type { StudentDashboard } from '../../api/types';
import { DataState, Empty, PageIntro } from '../../components/ui';
import { useLoad } from '../../lib/hooks';

/** Liens courts des notifications étudiant (/etudiant/convention, /suivi, /soutenance) vers le dossier concerné. */
export function StudentShortcut({ target }: { target: 'agreement' | 'defense' }) {
  const state = useLoad(() => api.get<StudentDashboard>('/me/dashboard'), []);
  return (
    <DataState state={state}>
      {(d) => {
        // Anciennes notifications à lien court : le stage prioritaire, ou le premier stage ayant une soutenance (D05).
        const id = target === 'agreement' ? d.agreementId
          : d.defenseId ?? d.internships?.find((i) => i.defenseId != null)?.defenseId ?? null;
        if (id) return <Navigate replace to={target === 'agreement' ? `/dossiers/${id}` : `/soutenances/${id}`} />;
        return <><PageIntro title={target === 'agreement' ? 'Convention' : 'Soutenance'} /><Empty>{target === 'agreement' ? 'Aucune convention pour le moment.' : 'Aucune soutenance planifiée.'}</Empty></>;
      }}
    </DataState>
  );
}

export function NotFoundPage() {
  return (
    <>
      <PageIntro title="Page introuvable" text="Cette adresse ne correspond à aucun écran accessible avec votre compte." />
      <a className="action secondary" href="/">Revenir à l’accueil</a>
    </>
  );
}
