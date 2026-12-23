/** Types alignés sur les DTO du backend (records Java). Instants en ISO 8601 UTC, dates civiles en AAAA-MM-JJ. */

export type Role = 'ETUDIANT' | 'ENTREPRISE' | 'ENSEIGNANT' | 'COORDINATEUR';

export interface YearView {
  id: number;
  label: string;
  status: string;
  current: boolean;
}
export interface ProgramView {
  id: number;
  code: string;
  label: string;
  yearsCount: number;
}
export interface CompanyInfo {
  id: number;
  name: string;
  status: string;
  manager: boolean;
  decisionReason: string | null;
}
export interface StudentInfo {
  studentNumber: string;
  programCode: string;
  programLabel: string;
  level: number;
  finalYear: boolean;
  cvDocumentId: number | null;
  skills: string | null;
  links: string | null;
}
export interface Me {
  authenticated: boolean;
  id: number | null;
  role: Role | null;
  fullName: string | null;
  email: string | null;
  currentYear: YearView | null;
  years: YearView[];
  company: CompanyInfo | null;
  student: StudentInfo | null;
  programs: ProgramView[];
  photoVersion: number | null;
}
/** Données personnelles : lues et modifiées uniquement par leur propriétaire. */
export interface Profile {
  phone: string | null;
  universityEmail: string | null;
  cin: string | null;
  apogeeCode: string | null;
  photoVersion: number | null;
}
export interface IdResponse {
  id: number;
}

export interface OfferCard {
  id: number;
  title: string;
  type: string;
  city: string;
  durationMonths: number;
  startDate: string;
  endDate: string;
  deadline: string;
  places: number;
  available: number;
  companyId: number;
  companyName: string;
  sector: string;
  skills: string[];
  programs: string[];
  status: string;
  myApplicationId: number | null;
  myApplicationStatus: string | null;
}
export interface CatalogPage {
  items: OfferCard[];
  page: number;
  size: number;
  total: number;
  facets: { cities: string[]; companies: { id: number; name: string }[]; skills: string[] };
  finalYear: boolean;
  programCode: string;
}
export interface Review {
  program: string;
  round: number;
  decision: string;
  reason: string | null;
  coordinator: string;
  decidedAt: string;
}
export interface OfferDetail {
  id: number;
  title: string;
  description: string;
  additionalInfo: string | null;
  type: string;
  durationMonths: number;
  startDate: string;
  endDate: string;
  deadline: string;
  city: string;
  location: string;
  places: number;
  reserved: number;
  status: string;
  reviewRound: number;
  refusalReason: string | null;
  closedReason: string | null;
  companyId: number;
  companyName: string;
  sector: string;
  companyCity: string;
  programIds: number[];
  programs: string[];
  skills: string[];
  reviews: Review[];
  applicationCounts: Record<string, number> | null;
  eligibility: { eligible: boolean; reason: string | null } | null;
  myApplicationId: number | null;
  yearLabel: string;
  yearArchived: boolean;
}
export interface OfferInput {
  title: string;
  description: string;
  additionalInfo: string | null;
  type: string;
  durationMonths: number;
  startDate: string;
  deadline: string;
  city: string;
  location: string;
  places: number;
  programIds: number[];
  skills: string[];
}
export interface CompanyOfferRow {
  id: number;
  title: string;
  type: string;
  status: string;
  deadline: string;
  startDate: string;
  places: number;
  reserved: number;
  applications: number;
  pending: number;
  refusalReason: string | null;
  yearLabel: string;
}
export interface PendingOffer {
  id: number;
  title: string;
  type: string;
  companyName: string;
  companyStatus: string;
  deadline: string;
  startDate: string;
  durationMonths: number;
  places: number;
  programs: string[];
  myPendingPrograms: string[];
  round: number;
}
/** File paginée des décisions restantes (GET /coordination/offers/pending-decisions). */
export interface PendingPage {
  items: PendingOffer[];
  page: number;
  size: number;
  total: number;
}
export interface CoordinatorOfferRow {
  id: number;
  title: string;
  type: string;
  status: string;
  companyName: string;
  city: string;
  deadline: string;
  places: number;
  applications: number;
  programs: string[];
}

export interface ApplicationRow {
  id: number;
  status: string;
  submittedAt: string;
  updatedAt: string;
  expiresAt: string | null;
  rejectionReason: string | null;
  message: string | null;
  offerId: number;
  offerTitle: string;
  offerType: string;
  city: string;
  startDate: string;
  endDate: string;
  companyName: string;
  studentId: number;
  studentName: string;
  studentEmail: string;
  studentNumber: string;
  programCode: string;
  level: number;
  finalYear: boolean;
  skills: string | null;
  links: string | null;
  cvDocumentId: number;
  letterDocumentId: number;
  interviewAt: string | null;
  interviewLocation: string | null;
  interviewLink: string | null;
  agreementId: number | null;
  agreementStatus: string | null;
  yearLabel: string;
  /** Statut effectif (une acceptation échue est EXPIREE avant la tâche) et confirmation possible, calculés par le serveur. */
  canConfirm: boolean;
  confirmBlockedReason: string | null;
}
export interface Confirmation {
  agreementId: number;
  cancelledApplicationIds: number[];
  alreadyConfirmed: boolean;
}

export type Relation = 'STUDENT' | 'MANAGER' | 'TUTOR' | 'SUPERVISOR' | 'JURY' | 'COORDINATOR';
export interface AgreementRow {
  id: number;
  status: string;
  reference: string | null;
  offerType: string;
  subject: string | null;
  startDate: string;
  endDate: string;
  studentId: number;
  studentName: string;
  studentNumber: string;
  programCode: string;
  companyId: number;
  companyName: string;
  companyCity: string;
  tutorId: number | null;
  tutorName: string | null;
  supervisorId: number | null;
  supervisorName: string | null;
  yearLabel: string;
  yearArchived: boolean;
  submittedAt: string | null;
  validatedAt: string | null;
  signedAt: string | null;
  defenseId: number | null;
  defenseStatus: string | null;
}
export interface ReportComment {
  id: number;
  authorName: string;
  authorRole: string;
  body: string;
  createdAt: string;
}
export interface Report {
  id: number;
  kind: string;
  title: string;
  documentId: number;
  submittedAt: string;
  comments: ReportComment[];
}
export interface Amendment {
  id: number;
  version: number;
  reason: string;
  newEndDate: string | null;
  newSubject: string | null;
  newMissions: string | null;
  newTutorId: number | null;
  newStipend: number | null;
  status: string;
  requestedAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
}
export interface Criterion {
  id: number;
  code: string;
  label: string;
  score: number | null;
}
export interface AgreementDetail {
  summary: AgreementRow;
  missions: string | null;
  hasStipend: boolean;
  monthlyStipend: number | null;
  submissionRound: number;
  refusalReason: string | null;
  cancelReason: string | null;
  generatedDocumentId: number | null;
  signedDocumentId: number | null;
  relations: Relation[];
  reports: Report[];
  amendments: Amendment[];
  evaluation: { average: number; comment: string | null; submittedAt: string; criteria: Criterion[] } | null;
  grid: Criterion[];
  supervisions: { teacherId: number; teacherName: string; assignedAt: string; endedAt: string | null }[];
  /** Hors PFE : note finale, mention et admission issues de l’évaluation du tuteur (RG37, RG41, RG42). */
  tutorResult: { finalGrade: number; mention: string; admitted: boolean } | null;
}

export interface DefenseRow {
  agreementId: number;
  reference: string;
  studentName: string;
  programCode: string;
  subject: string | null;
  companyName: string;
  endDate: string;
  finalReport: boolean;
  finalReportDocumentId: number | null;
  tutorEvaluated: boolean;
  supervisorId: number | null;
  supervisorName: string | null;
  defenseId: number | null;
  status: string | null;
  roomId: number | null;
  roomCode: string | null;
  startsAt: string | null;
  endsAt: string | null;
  juryRole: string | null;
  myGrade: number | null;
  finalGrade: number | null;
  mention: string | null;
  readiness: DefenseReadiness;
  missing: DefenseMissing[];
}
/** État de préparation calculé par le serveur (même règle que la planification). */
export type DefenseReadiness = 'PLANIFIEE' | 'PRETE' | 'PREREQUIS_MANQUANT';
export type DefenseMissing = 'ENCADRANT' | 'JURY' | 'RAPPORT_FINAL';
export interface GradeLine {
  teacherId: number;
  teacher: string;
  role: string;
  grade: number | null;
}
export interface MinutesView {
  minutesId: number | null;
  version: number | null;
  validated: boolean;
  expectedGrades: number;
  enteredGrades: number;
  tutorEvaluated: boolean;
  juryAverage: number | null;
  tutorGrade: number | null;
  juryWeight: number;
  tutorWeight: number;
  finalGrade: number | null;
  mention: string | null;
  admitted: boolean | null;
  documentId: number | null;
  grades: GradeLine[];
}
export interface DefenseDetail {
  id: number;
  agreementId: number;
  status: string;
  roomId: number | null;
  roomLabel: string | null;
  startsAt: string | null;
  endsAt: string | null;
  jury: { teacherId: number; name: string; role: string }[];
  minutes: MinutesView | null;
  amendments: {
    id: number;
    teacherId: number;
    teacherName: string;
    newGrade: number;
    reason: string;
    status: string;
    requestedAt: string;
    decidedAt: string | null;
    decisionReason: string | null;
  }[];
  juror: boolean;
  myGrade: number | null;
}
export interface Room {
  id: number;
  code: string;
  label: string;
  capacity: number;
}
export interface Booking {
  resource: string;
  resourceId: number;
  label: string;
  defenseId: number | null;
  startsAt: string;
  endsAt: string;
  reason: string | null;
}

export interface Deadline {
  kind: string;
  label: string;
  at: string | null;
  date: string | null;
  link: string | null;
}
/** Proposition acceptée par l’entreprise, à confirmer avant son échéance (RG22). */
export interface Proposal {
  applicationId: number;
  offerId: number;
  offerTitle: string;
  companyName: string;
  city: string;
  startDate: string;
  endDate: string;
  expiresAt: string;
}
export interface StudentDashboard {
  yearLabel: string;
  applicationsByStatus: Record<string, number>;
  activeApplications: number;
  maxActiveApplications: number;
  proposals: Proposal[];
  confirmationDays: number;
  agreementId: number | null;
  agreementStatus: string | null;
  agreementReference: string | null;
  companyName: string | null;
  startDate: string | null;
  endDate: string | null;
  supervisorName: string | null;
  tutorName: string | null;
  reportsCount: number;
  finalReport: boolean;
  defenseId: number | null;
  defenseStatus: string | null;
  defenseAt: string | null;
  finalGrade: number | null;
  mention: string | null;
  deadlines: Deadline[];
  /** Admission du stage prioritaire ; hors PFE, résultat issu de la seule évaluation du tuteur (D04). */
  admitted: boolean | null;
  /** Tous les stages non annulés de l’année, par identifiant stable de convention (D05). */
  internships: InternshipSummary[];
}
export interface InternshipSummary {
  agreementId: number;
  offerType: string;
  status: string;
  reference: string | null;
  companyName: string;
  startDate: string;
  endDate: string;
  supervisorName: string | null;
  tutorName: string | null;
  reportsCount: number;
  finalReport: boolean;
  defenseId: number | null;
  defenseStatus: string | null;
  defenseAt: string | null;
  finalGrade: number | null;
  mention: string | null;
  admitted: boolean | null;
  resultBasis: 'JURY_ET_TUTEUR' | 'TUTEUR';
  deadlines: Deadline[];
}
export interface TeacherLoad {
  id: number;
  fullName: string;
  email: string;
  department: string | null;
  active: boolean;
  supervised: number;
  maxSupervised: number;
  juries: number;
}
export interface CoordinatorDashboard {
  yearId: number;
  yearLabel: string;
  archived: boolean;
  programIds: number[];
  offersByStatus: Record<string, number>;
  publishedOffers: number;
  pendingOffers: number;
  pendingCompanies: number;
  placement: { programId: number; programCode: string; students: number; placed: number; rate: number | null }[];
  sectors: { label: string; count: number }[];
  cities: { label: string; count: number }[];
  pendingAgreementsCount: number;
  pendingAgreements: {
    id: number;
    studentName: string;
    programCode: string;
    companyName: string;
    startDate: string;
    submittedAt: string;
  }[];
  agreementsByStatus: Record<string, number>;
  supervisorLoad: TeacherLoad[];
  upcomingDefenses: number;
}
export interface NotificationView {
  id: number;
  title: string;
  body: string;
  link: string | null;
  createdAt: string;
  readAt: string | null;
}
export interface AccountRow {
  invitationPending: boolean;
  id: number;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
  createdAt: string;
  detail: string | null;
  programCode: string | null;
  companyId: number | null;
  companyStatus: string | null;
}
export interface Paged<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}
export interface CompanyRow {
  id: number;
  name: string;
  sector: string;
  city: string;
  status: string;
  manager: string;
  managerEmail: string;
  createdAt: string;
  decisionReason: string | null;
}
export interface MemberRow {
  id: number;
  fullName: string;
  email: string;
  manager: boolean;
  jobTitle: string | null;
  active: boolean;
  invitationPending: boolean;
}
export interface AuditView {
  id: number;
  occurredAt: string;
  actor: string | null;
  action: string;
  entityType: string;
  entityId: number | null;
  program: string | null;
  reason: string | null;
  details: string | null;
}
export interface ParameterView {
  key: string;
  label: string;
  value: number;
  version: number;
  min: number;
  max: number;
  changedAt: string | null;
  changedBy: string | null;
}
