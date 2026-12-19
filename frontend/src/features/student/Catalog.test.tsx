import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import type { CatalogPage, Me } from '../../api/types';
import { CatalogPageView } from './Catalog';

vi.mock('../../session/session', () => ({
  useMe: (): Partial<Me> => ({
    currentYear: { id: 1, label: '2026-2027', status: 'ACTIVE', current: true },
    student: {
      programCode: 'IID',
      programLabel: 'Ingénierie informatique et données',
      level: 5,
      finalYear: true,
      studentNumber: 'X',
      cvDocumentId: null,
      phone: null,
      skills: null,
      links: null,
    },
  }),
}));

const page = (total: number): CatalogPage => ({
  items: total
    ? [
        {
          id: 4,
          title: 'Analyse des déplacements urbains',
          type: 'PFE',
          city: 'Rabat',
          durationMonths: 5,
          startDate: '2027-02-15',
          endDate: '2027-07-15',
          deadline: '2026-12-18',
          places: 2,
          available: 1,
          companyId: 2,
          companyName: 'Observatoire fictif',
          sector: 'Transport',
          skills: ['SQL'],
          programs: ['IID'],
          status: 'PUBLIEE',
          myApplicationId: null,
          myApplicationStatus: null,
        },
      ]
    : [],
  page: 0,
  size: 10,
  total,
  facets: { cities: ['Rabat'], companies: [{ id: 2, name: 'Observatoire fictif' }], skills: ['SQL'] },
  finalYear: true,
  programCode: 'IID',
});

function Where() {
  const l = useLocation();
  return <div data-testid="where">{l.search}</div>;
}

function Back() {
  const navigate = useNavigate();
  return (
    <button type="button" onClick={() => navigate(-1)}>
      Retour
    </button>
  );
}

describe('catalogue', () => {
  afterEach(() => vi.restoreAllMocks());

  it('conserve les filtres dans l’URL et propose d’effacer quand rien ne correspond', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(
      async (url) =>
        new Response(JSON.stringify(page(String(url).includes('city=Rabat') ? 0 : 1)), {
          headers: { 'Content-Type': 'application/json' },
        }),
    );
    render(
      <MemoryRouter initialEntries={['/offres']}>
        <Routes>
          <Route
            path="/offres"
            element={
              <>
                <CatalogPageView />
                <Where />
              </>
            }
          />
        </Routes>
      </MemoryRouter>,
    );
    expect(await screen.findByRole('link', { name: 'Analyse des déplacements urbains' })).toHaveAttribute(
      'href',
      '/offres/4',
    );
    expect(screen.getByRole('status')).toHaveTextContent('1 offre');

    await userEvent.selectOptions(screen.getByLabelText('Ville'), 'Rabat');
    await userEvent.click(screen.getByRole('button', { name: 'Rechercher' }));
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('?city=Rabat'));
    expect(await screen.findByText(/Aucune offre ne correspond/)).toBeInTheDocument();
    expect(String(fetchMock.mock.calls.at(-1)?.[0])).toContain('/api/v1/catalog/offers?city=Rabat&page=0&size=10');

    await userEvent.click(screen.getAllByRole('button', { name: 'Effacer les filtres' })[0]);
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent(''));
  });

  it('affiche dans les listes les filtres venus de l’URL une fois les facettes chargées', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      async () => new Response(JSON.stringify(page(1)), { headers: { 'Content-Type': 'application/json' } }),
    );
    render(
      <MemoryRouter initialEntries={['/offres?skill=SQL&city=Rabat&companyId=2']}>
        <Routes>
          <Route path="/offres" element={<CatalogPageView />} />
        </Routes>
      </MemoryRouter>,
    );
    await screen.findByRole('link', { name: 'Analyse des déplacements urbains' });
    expect(screen.getByLabelText('Compétence')).toHaveValue('SQL');
    expect(screen.getByLabelText('Ville')).toHaveValue('Rabat');
    expect(screen.getByLabelText('Entreprise')).toHaveValue('2');
    expect(screen.getByRole('button', { name: /^Filtres\s*3 actifs$/ })).toHaveAttribute('aria-expanded', 'false');
    expect(screen.getByRole('list', { name: 'Critères appliqués' }).querySelectorAll('li')).toHaveLength(3);
  });

  it('garde le focus sur la recherche après Entrée, annonce le résultat une fois et retire un critère', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      async () => new Response(JSON.stringify(page(1)), { headers: { 'Content-Type': 'application/json' } }),
    );
    render(
      <MemoryRouter initialEntries={['/offres?type=PFE']}>
        <Routes>
          <Route
            path="/offres"
            element={
              <>
                <CatalogPageView />
                <Where />
              </>
            }
          />
        </Routes>
      </MemoryRouter>,
    );
    await screen.findByRole('link', { name: 'Analyse des déplacements urbains' });
    const input = screen.getByLabelText('Recherche');
    await userEvent.type(input, 'données{Enter}');
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('?q=donn%C3%A9es&type=PFE'));
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('1 offre pour cette recherche'));
    expect(screen.getAllByRole('status')).toHaveLength(1);
    expect(screen.getByLabelText('Recherche')).toBe(input);
    expect(input).toHaveFocus();
    expect(screen.getByLabelText('Type')).toHaveValue('PFE');

    await userEvent.click(screen.getByRole('button', { name: 'Retirer type : PFE' }));
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('?q=donn%C3%A9es'));
    expect(screen.getByLabelText('Type')).toHaveValue('');
    expect(input).toHaveFocus();
  });

  it('garde le formulaire accordé à l’URL si on revient aussitôt après avoir retiré un critère', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      async () => new Response(JSON.stringify(page(1)), { headers: { 'Content-Type': 'application/json' } }),
    );
    const history = ['/offres?type=PFE', '/offres?q=SQL&type=PFE'];
    render(
      <MemoryRouter initialEntries={history} initialIndex={1}>
        <Routes>
          <Route
            path="/offres"
            element={
              <>
                <CatalogPageView />
                <Where />
                <Back />
              </>
            }
          />
        </Routes>
      </MemoryRouter>,
    );
    await screen.findByRole('link', { name: 'Analyse des déplacements urbains' });
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Retirer recherche : SQL' }));
      fireEvent.click(screen.getByRole('button', { name: 'Retour' }));
    });
    await waitFor(() => expect(screen.getByTestId('where')).toHaveTextContent('?q=SQL&type=PFE'));
    expect(screen.getByLabelText('Recherche')).toHaveValue('SQL');
  });
});
