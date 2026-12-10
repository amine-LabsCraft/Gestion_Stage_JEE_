import { act, render, screen, waitFor } from '@testing-library/react';
import type { Me } from '../api/types';
import { SessionProvider, useSession } from './session';

const get = vi.fn();
vi.mock('../api/client', () => ({
  api: { get: (path: string) => get(path), post: vi.fn(), refreshCsrf: vi.fn(() => Promise.resolve()) },
  onUnauthorized: vi.fn(),
}));
const hardNavigate = vi.fn();
vi.mock('./navigate', () => ({ hardNavigate: (path: string) => hardNavigate(path) }));

const me = (id: number, role: Me['role'], fullName: string) => ({ authenticated: true, id, role, fullName }) as Me;

function Who() {
  const { me: current } = useSession();
  return <p>{current?.fullName ?? 'anonyme'}</p>;
}

function setVisible() {
  Object.defineProperty(document, 'visibilityState', { configurable: true, value: 'visible' });
  document.dispatchEvent(new Event('visibilitychange'));
}

beforeEach(() => { get.mockReset(); hardNavigate.mockReset(); });

test('un onglet resté sur un ancien compte repart sur le compte connecté ailleurs', async () => {
  get.mockResolvedValueOnce(me(38, 'ETUDIANT', 'Étudiant fictif'));
  render(<SessionProvider><Who /></SessionProvider>);
  expect(await screen.findByText('Étudiant fictif')).toBeInTheDocument();

  get.mockResolvedValueOnce(me(2, 'COORDINATEUR', 'Coordination fictive'));
  await act(async () => setVisible());
  await waitFor(() => expect(hardNavigate).toHaveBeenCalledWith('/coordination'));
});

test('aucune navigation quand le compte n’a pas changé', async () => {
  get.mockResolvedValue(me(38, 'ETUDIANT', 'Étudiant fictif'));
  render(<SessionProvider><Who /></SessionProvider>);
  await screen.findByText('Étudiant fictif');
  await act(async () => setVisible());
  await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
  expect(hardNavigate).not.toHaveBeenCalled();
});

test('une déconnexion dans un autre onglet ramène à la connexion', async () => {
  get.mockResolvedValueOnce(me(38, 'ETUDIANT', 'Étudiant fictif'));
  render(<SessionProvider><Who /></SessionProvider>);
  await screen.findByText('Étudiant fictif');
  get.mockResolvedValueOnce({ authenticated: false, id: null } as Me);
  await act(async () => setVisible());
  await waitFor(() => expect(hardNavigate).toHaveBeenCalledWith('/connexion'));
});
