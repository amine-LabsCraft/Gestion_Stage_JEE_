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
