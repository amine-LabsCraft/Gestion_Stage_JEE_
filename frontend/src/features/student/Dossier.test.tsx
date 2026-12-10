import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import type { ApplicationRow, Me, StudentDashboard } from '../../api/types';
import { DossierPage } from './Dossier';

vi.mock('../../session/session', () => ({
  useMe: (): Partial<Me> => ({ fullName: 'Amine Ait Ali', currentYear: { id: 1, label: '2026-2027', status: 'ACTIVE', current: true },
    student: { programCode: 'IID', programLabel: 'Informatique et Ingénierie des Données', level: 5, finalYear: true, studentNumber: 'X', cvDocumentId: null, phone: null, skills: null, links: null } }),
}));

const app = (id: number, status: string, extra: Partial<ApplicationRow> = {}) => ({
  id, offerId: id, offerTitle: `Offre fictive ${id}`, offerType: 'PFE', companyName: `Entreprise ${id}`, status, submittedAt: '2026-11-16T10:00:00Z',
  interviewAt: null, interviewLocation: null, interviewLink: null, expiresAt: null, rejectionReason: null, agreementId: null, cvDocumentId: 1,
  letterDocumentId: 2, ...extra,
}) as unknown as ApplicationRow;

const proposal = (id: number, title: string, company: string, expiresAt: string) => ({
  applicationId: id, offerId: id, offerTitle: title, companyName: company, city: 'Rabat', startDate: '2027-02-15', endDate: '2027-07-14', expiresAt,
});

const dashboard: StudentDashboard = {
  yearLabel: '2026-2027', applicationsByStatus: { SOUMISE: 1, ACCEPTEE: 2 }, activeApplications: 1, maxActiveApplications: 5,
  proposals: [proposal(3, 'Pipeline de données', 'Atlas fictif', '2026-12-15T12:00:00Z'), proposal(2, 'Analyse des déplacements', 'Observatoire fictif', '2026-12-16T16:00:00Z')],
  confirmationDays: 7, agreementId: null, agreementStatus: null, agreementReference: null, companyName: null, startDate: null, endDate: null,
  supervisorName: null, tutorName: null, reportsCount: 0, finalReport: false, defenseId: null, defenseStatus: null, defenseAt: null,
  finalGrade: null, mention: null,
  deadlines: [{ kind: 'CONFIRMATION', label: 'Confirmer « Pipeline de données »', at: '2026-12-15T12:00:00Z', date: null, link: '/etudiant/candidatures' },
    { kind: 'CONFIRMATION', label: 'Confirmer « Analyse des déplacements »', at: '2026-12-16T16:00:00Z', date: null, link: '/etudiant/candidatures' }],
};

describe('dossier étudiant', () => {
  afterEach(() => vi.restoreAllMocks());

  it('sépare le quota RG17 des propositions, avec une seule étape courante et le choix accessible', async () => {
    const apps = [app(1, 'SOUMISE'), app(2, 'ACCEPTEE'), app(3, 'ACCEPTEE'), app(4, 'ENTRETIEN', { interviewAt: '2026-12-20T10:00:00Z' })];
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => new Response(
      JSON.stringify(String(url).includes('/me/dashboard') ? dashboard : apps), { headers: { 'Content-Type': 'application/json' } }));
    render(<MemoryRouter><DossierPage /></MemoryRouter>);

    expect(await screen.findByText('1 candidature active sur 5 autorisées.')).toBeInTheDocument();
    expect(screen.getByText(/^2 propositions à confirmer, la première avant le 15 décembre 2026/)).toBeInTheDocument();
    const steps = document.querySelectorAll('ol.timeline [aria-current="step"]');
    expect(steps).toHaveLength(1);
    expect(steps[0]).toHaveTextContent('Proposition à confirmer');

    const choices = screen.getByRole('list', { name: 'Propositions à confirmer' });
    expect(within(choices).getAllByRole('listitem')).toHaveLength(2);
    expect(within(choices).getByText('Pipeline de données')).toBeInTheDocument();
    expect(within(choices).getByText('Atlas fictif · Rabat')).toBeInTheDocument();
    expect(within(choices).getByText(/À confirmer avant le 16 décembre 2026/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Comparer mes propositions' })).toHaveAttribute('href', '/etudiant/candidatures');
    expect(screen.queryByText(/sous 7 jours/)).not.toBeInTheDocument();
  });
});
