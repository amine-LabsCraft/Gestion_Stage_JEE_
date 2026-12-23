/** Libellés textuels des états : chaque état visible a un texte (DESIGN.md). */

export type Tone = 'ok' | 'wait' | 'inactive' | 'danger';

const STATUS: Record<string, [string, Tone]> = {
  // Offres
  'OFFER:BROUILLON': ['Brouillon', 'inactive'],
  'OFFER:EN_ATTENTE': ['En validation', 'wait'],
  'OFFER:PUBLIEE': ['Publiée', 'ok'],
  'OFFER:REFUSEE': ['Refusée', 'danger'],
  'OFFER:CLOTUREE': ['Clôturée', 'inactive'],
  // Candidatures
  'APP:SOUMISE': ['Envoyée', 'inactive'],
  'APP:EN_EXAMEN': ['En examen', 'inactive'],
  'APP:ENTRETIEN': ['Entretien', 'wait'],
  'APP:ACCEPTEE': ['Acceptée · à confirmer', 'wait'],
  'APP:REFUSEE': ['Refusée', 'danger'],
  'APP:RETIREE': ['Retirée', 'inactive'],
  'APP:CONFIRMEE': ['Confirmée', 'ok'],
  'APP:ANNULEE': ['Annulée', 'inactive'],
  'APP:EXPIREE': ['Expirée', 'danger'],
  // Conventions
  'AGR:BROUILLON': ['À compléter', 'wait'],
  'AGR:A_VALIDER': ['À valider', 'wait'],
  'AGR:VALIDEE': ['Validée · à signer', 'wait'],
  'AGR:SIGNEE': ['Signée', 'ok'],
  'AGR:REFUSEE': ['Refusée · à corriger', 'danger'],
  'AGR:ANNULEE': ['Annulée', 'inactive'],
  // Entreprises
  'COMPANY:EN_ATTENTE': ['En attente de validation', 'wait'],
  'COMPANY:VALIDEE': ['Validée', 'ok'],
  'COMPANY:REFUSEE': ['Refusée', 'danger'],
  // Soutenances
  'DEF:JURY_CONSTITUE': ['Jury constitué · à planifier', 'wait'],
  'DEF:PLANIFIEE': ['Planifiée', 'ok'],
  'DEF:PV_VALIDE': ['PV validé', 'ok'],
  // Avenants
  'AMD:DEMANDE': ['Demandé', 'wait'],
  'AMD:APPROUVE': ['Approuvé', 'ok'],
  'AMD:APPROUVEE': ['Approuvée', 'ok'],
  'AMD:REFUSE': ['Refusé', 'danger'],
  'AMD:REFUSEE': ['Refusée', 'danger'],
};

export type StatusKind = 'OFFER' | 'APP' | 'AGR' | 'COMPANY' | 'DEF' | 'AMD';

export function status(kind: StatusKind, value: string | null | undefined): { label: string; tone: Tone } {
  if (!value) return { label: 'Non commencé', tone: 'inactive' };
  const found = STATUS[`${kind}:${value}`];
  return found ? { label: found[0], tone: found[1] } : { label: value, tone: 'inactive' };
}

export const OFFER_TYPES: Record<string, string> = {
  STAGE_INITIATION: 'Stage d’initiation',
  STAGE_ETE: 'Stage d’été',
  PFE: 'PFE',
};

export const ROLES: Record<string, string> = {
  ETUDIANT: 'Étudiant',
  ENTREPRISE: 'Entreprise',
  ENSEIGNANT: 'Enseignant',
  COORDINATEUR: 'Coordinateur',
};

export const JURY_ROLES: Record<string, string> = {
  ENCADRANT: 'Encadrant',
  PRESIDENT: 'Président',
  MEMBRE: 'Membre',
};

export const MENTIONS: Record<string, string> = {
  AJOURNE: 'Ajourné',
  PASSABLE: 'Passable',
  ASSEZ_BIEN: 'Assez bien',
  BIEN: 'Bien',
  TRES_BIEN: 'Très bien',
};

export const AUTHOR_ROLES: Record<string, string> = {
  ENCADRANT: 'Encadrant',
  TUTEUR: 'Tuteur',
  ETUDIANT: 'Étudiant',
  COORDINATEUR: 'Coordination',
};

/** Libellés des codes d’historique émis par l’application. Un code absent de cette liste s’affiche tel quel. */
export const AUDIT_ACTIONS: Record<string, string> = {
  ANNEE_ARCHIVEE: 'Année archivée',
  ANNEE_OUVERTE: 'Année ouverte',
  AVENANT_APPROUVE: 'Avenant approuvé',
  AVENANT_DEMANDE: 'Avenant demandé',
  AVENANT_REFUSE: 'Avenant refusé',
  CANDIDATURE_ACCEPTEE: 'Candidature acceptée',
  CANDIDATURE_ANNULEE: 'Candidature annulée',
  CANDIDATURE_CONFIRMEE: 'Stage confirmé par l’étudiant',
  CANDIDATURE_DEPOSEE: 'Candidature déposée',
  CANDIDATURE_EXPIREE: 'Candidature expirée',
  CANDIDATURE_REFUSEE: 'Candidature refusée',
  COMPTE_ACTIVE: 'Compte réactivé',
  COMPTE_DESACTIVE: 'Compte désactivé',
  COMPTE_SUPPRIME: 'Compte supprimé',
  CONVENTION_ANNULEE: 'Convention annulée',
  CONVENTION_CREEE: 'Convention créée',
  CONVENTION_REFUSEE: 'Convention refusée',
  CONVENTION_REPRISE: 'Convention reprise',
  CONVENTION_SIGNEE: 'Convention signée',
  CONVENTION_SOUMISE: 'Convention soumise',
  CONVENTION_VALIDEE: 'Convention validée',
  CREATION_ENSEIGNANT: 'Compte enseignant créé',
  CREATION_TUTEUR: 'Compte tuteur créé',
  ENCADRANT_AFFECTE: 'Encadrant affecté',
  ENCADRANT_REAFFECTE: 'Encadrant remplacé',
  ENTREPRISE_REFUSEE: 'Entreprise refusée',
  ENTREPRISE_VALIDEE: 'Entreprise validée',
  EVALUATION_TUTEUR: 'Évaluation du tuteur saisie',
  JURY_CONSTITUE: 'Jury constitué',
  JURY_MODIFIE: 'Jury modifié',
  OFFRE_CLOTUREE: 'Offre clôturée',
  OFFRE_CORRIGEE: 'Offre corrigée',
  OFFRE_CREEE: 'Offre créée',
  OFFRE_FILIERE_APPROUVEE: 'Offre approuvée par une filière',
  OFFRE_PUBLIEE: 'Offre publiée',
  OFFRE_PUBLIEE_MODIFIEE: 'Offre publiée modifiée',
  OFFRE_REFUSEE: 'Offre refusée',
  OFFRE_SOUMISE: 'Offre soumise',
  OFFRE_SUPPRIMEE: 'Offre supprimée',
  PARAMETRE_MODIFIE: 'Paramètre modifié',
  PASSWORD_INVITATION_SENT: 'Invitation envoyée',
  PASSWORD_RESET_REQUESTED: 'Réinitialisation du mot de passe demandée',
  PV_VALIDE: 'Procès-verbal validé',
  RAPPORT_FINAL_DEPOSE: 'Rapport final déposé',
  RAPPORT_FINAL_REMPLACE: 'Rapport final remplacé',
  RECTIFICATION_APPROUVEE: 'Rectification de note approuvée',
  RECTIFICATION_DEMANDEE: 'Rectification de note demandée',
  RECTIFICATION_REFUSEE: 'Rectification de note refusée',
  SOUTENANCE_PLANIFIEE: 'Soutenance planifiée',
  SOUTENANCE_REPLANIFIEE: 'Soutenance replanifiée',
};

const PARAMETER_UNITS: Record<string, string> = {
  'application.maxActive': 'candidatures',
  'supervision.maxStudents': 'étudiants',
  'defense.jurySize': 'enseignants',
};

/** Unité d’un paramètre : entre parenthèses dans le libellé du serveur, sinon selon sa clé. */
export function parameterUnit(key: string, label: string): string | undefined {
  const written = /\(([^()]+)\)\s*$/.exec(label)?.[1];
  if (written) return written;
  return PARAMETER_UNITS[key] ?? (key.startsWith('grade.') ? 'sur 20' : undefined);
}
