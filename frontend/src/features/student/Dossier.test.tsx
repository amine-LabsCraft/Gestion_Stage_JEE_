import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import type { ApplicationRow, InternshipSummary, Me, StudentDashboard } from '../../api/types';
import { DossierPage } from './Dossier';

vi.mock('../../session/session', () => ({
  useMe: (): Partial<Me> => ({
    fullName: 'Amine Ait Ali',
    currentYear: { id: 1, label: '2026-2027', status: 'ACTIVE', current: true },
    student: {
      programCode: 'IID',
      programLabel: 'Informatique et Ingénierie des Données',
      level: 5,
      finalYear: true,
      studentNumber: 'X',
      cvDocumentId: null,
      skills: null,
      links: null,
    },
  }),
}));

const app = (id: number, status: string, extra: Partial<ApplicationRow> = {}) =>
  ({
    id,
    yearLabel: '2026-2027',
    offerId: id,
    offerTitle: `Offre fictive ${id}`,
    offerType: 'PFE',
    companyName: `Entreprise ${id}`,
    status,
    submittedAt: '2026-11-16T10:00:00Z',
    interviewAt: null,
    interviewLocation: null,
    interviewLink: null,
    expiresAt: null,
    rejectionReason: null,
    agreementId: null,
    cvDocumentId: 1,
    letterDocumentId: 2,
    ...extra,
  }) as unknown as ApplicationRow;

const proposal = (id: number, title: string, company: string, expiresAt: string) => ({
  applicationId: id,
  offerId: id,
  offerTitle: title,
  companyName: company,
  city: 'Rabat',
  startDate: '2027-02-15',
  endDate: '2027-07-14',
  expiresAt,
});

const dashboard: StudentDashboard = {
  yearLabel: '2026-2027',
  applicationsByStatus: { SOUMISE: 1, ACCEPTEE: 2 },
  activeApplications: 1,
  maxActiveApplications: 5,
  proposals: [
    proposal(3, 'Pipeline de données', 'Atlas fictif', '2026-12-15T12:00:00Z'),
    proposal(2, 'Analyse des déplacements', 'Observatoire fictif', '2026-12-16T16:00:00Z'),
  ],
  confirmationDays: 7,
  agreementId: null,
  agreementStatus: null,
  agreementReference: null,
  companyName: null,
  startDate: null,
  endDate: null,
  supervisorName: null,
  tutorName: null,
  reportsCount: 0,
  finalReport: false,
  defenseId: null,
  defenseStatus: null,
  defenseAt: null,
  finalGrade: null,
  mention: null,
  admitted: null,
  internships: [],
  deadlines: [
    {
      kind: 'CONFIRMATION',
      label: 'Confirmer « Pipeline de données »',
      at: '2026-12-15T12:00:00Z',
      date: null,
      link: '/etudiant/candidatures',
    },
    {
      kind: 'CONFIRMATION',
      label: 'Confirmer « Analyse des déplacements »',
      at: '2026-12-16T16:00:00Z',
      date: null,
      link: '/etudiant/candidatures',
    },
  ],
};

describe('dossier étudiant', () => {
  afterEach(() => vi.restoreAllMocks());

  it('sépare le quota RG17 des propositions, avec une seule étape courante et le choix accessible', async () => {
    const apps = [
      app(1, 'SOUMISE'),
      app(2, 'ACCEPTEE'),
      app(3, 'ACCEPTEE'),
      app(4, 'ENTRETIEN', { interviewAt: '2026-12-20T10:00:00Z' }),
    ];
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      async (url) =>
        new Response(JSON.stringify(String(url).includes('/me/dashboard') ? dashboard : apps), {
          headers: { 'Content-Type': 'application/json' },
        }),
    );
    render(
      <MemoryRouter>
        <DossierPage />
      </MemoryRouter>,
    );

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
    expect(screen.getByRole('link', { name: 'Comparer mes propositions' })).toHaveAttribute(
      'href',
      '/etudiant/candidatures',
    );
    expect(screen.queryByText(/sous 7 jours/)).not.toBeInTheDocument();
  });
  it('guide la première visite sans reprendre une confirmation d’une année antérieure', async () => {
    const empty = { ...dashboard, applicationsByStatus: {}, activeApplications: 0, proposals: [], deadlines: [] };
    const history = [app(6, 'CONFIRMEE', { yearLabel: '2025-2026' })];
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      async (url) =>
        new Response(JSON.stringify(String(url).includes('/me/dashboard') ? empty : history), {
          headers: { 'Content-Type': 'application/json' },
        }),
    );
    render(
      <MemoryRouter>
        <DossierPage />
      </MemoryRouter>,
    );
    expect(await screen.findByRole('link', { name: 'Explorer les offres' })).toHaveAttribute('href', '/offres');
    expect(document.querySelector('ol.timeline [aria-current="step"]')).toHaveTextContent('Candidatures');
    expect(screen.queryByText('Stage confirmé')).not.toBeInTheDocument();
  });
  it('rend les deux stages de l’année accessibles et affiche le résultat hors PFE (D04, D05)', async () => {
    const internship = (
      agreementId: number,
      offerType: string,
      extra: Partial<InternshipSummary> = {},
    ): InternshipSummary => ({
      agreementId,
      offerType,
      status: 'SIGNEE',
      reference: `CONV-2026-000${agreementId}`,
      companyName: `Entreprise ${agreementId}`,
      startDate: '2027-01-01',
      endDate: '2027-01-31',
      supervisorName: 'Enseignant fictif',
      tutorName: 'Tuteur fictif',
      reportsCount: 1,
      finalReport: false,
      defenseId: null,
      defenseStatus: null,
      defenseAt: null,
      finalGrade: null,
      mention: null,
      admitted: null,
      resultBasis: offerType === 'PFE' ? 'JURY_ET_TUTEUR' : 'TUTEUR',
      deadlines: [],
      ...extra,
    });
    const two: StudentDashboard = {
      ...dashboard,
      applicationsByStatus: { CONFIRMEE: 2 },
      activeApplications: 0,
      proposals: [],
      deadlines: [],
      agreementId: 7,
      agreementStatus: 'SIGNEE',
      agreementReference: 'CONV-2026-0007',
      companyName: 'Entreprise 7',
      startDate: '2027-01-01',
      endDate: '2027-01-31',
      finalGrade: 15,
      mention: 'BIEN',
      admitted: true,
      internships: [
        internship(7, 'STAGE_INITIATION', { finalGrade: 15, mention: 'BIEN', admitted: true }),
        internship(8, 'PFE', { startDate: '2027-02-01', endDate: '2027-05-31', defenseId: 4 }),
      ],
    };
    const apps = [
      app(7, 'CONFIRMEE', { offerType: 'STAGE_INITIATION', agreementId: 7 }),
      app(8, 'CONFIRMEE', { agreementId: 8 }),
    ];
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      async (url) =>
        new Response(JSON.stringify(String(url).includes('/me/dashboard') ? two : apps), {
          headers: { 'Content-Type': 'application/json' },
        }),
    );
    render(
      <MemoryRouter>
        <DossierPage />
      </MemoryRouter>,
    );
    const panel = (await screen.findByRole('heading', { name: 'Mes stages de l’année' })).closest(
      'article',
    ) as HTMLElement;
    const links = within(panel)
      .getAllByRole('link', { name: 'Ouvrir ce dossier' })
      .map((l) => l.getAttribute('href'));
    expect(links).toEqual(['/dossiers/7', '/dossiers/8']);
    expect(within(panel).getByRole('link', { name: 'Voir la soutenance' })).toHaveAttribute('href', '/soutenances/4');
    expect(screen.getByText('Note du tuteur 15,00 / 20 · Bien · Admis')).toBeInTheDocument();
  });
});
