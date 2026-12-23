import { StrictMode } from 'react';
import { render, screen, cleanup } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { BrowserRouter, useLocation } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, expect, test } from 'vitest';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { PasswordPage, ForgotPage, AccountProfile, Strength } from './Passwords';
import { capturePasswordLink } from './passwordLink';
import { SessionProvider, useSession } from '../../session/session';
import { AnnounceProvider } from '../../session/announce';

const server = setupServer(
  http.get('*/api/v1/session/csrf', () =>
    HttpResponse.json({ token: crypto.getRandomValues(new Uint32Array(8)).join('-') }),
  ),
);
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
afterEach(() => {
  cleanup();
  history.replaceState(null, '', '/');
  server.resetHandlers();
});
afterAll(() => server.close());

function fragment() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  const raw = btoa(String.fromCharCode(...bytes))
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replaceAll('=', '');
  history.replaceState(null, '', '/mot-de-passe#jeton=' + raw);
  capturePasswordLink();
  return raw;
}

function RouterProbe() {
  const route = useLocation();
  return <output data-testid="fragment">{String(route.hash.length + window.location.hash.length)}</output>;
}

test('efface le fragment avant tout POST puis présente les erreurs du serveur', async () => {
  const raw = fragment();
  let checked = false;
  server.use(
    http.post('*/api/v1/session/password/check', async ({ request }) => {
      checked = location.hash.length === 0 && !request.url.includes(raw) && (await request.text()).includes(raw);
      return HttpResponse.json({ purpose: 'INVITATION', maskedEmail: 'i***@ens.stageensa.example' });
    }),
    http.post('*/api/v1/session/password/set', () =>
      HttpResponse.json(
        { code: 'PASSWORD_TOO_WEAK', detail: 'Choisissez une phrase plus difficile à deviner.' },
        { status: 400 },
      ),
    ),
  );
  render(
    <StrictMode>
      <BrowserRouter>
        <RouterProbe />
        <PasswordPage />
      </BrowserRouter>
    </StrictMode>,
  );
  const field = await screen.findByLabelText('Nouveau mot de passe');
  expect(checked).toBe(true);
  expect(screen.getByTestId('fragment')).toHaveTextContent(/^0$/);
  expect(location.href.includes(raw)).toBe(false);
  expect(field).toHaveAttribute('autocomplete', 'new-password');
  const user = userEvent.setup();
  await user.type(field, crypto.getRandomValues(new Uint32Array(4)).join('-'));
  await user.click(screen.getByRole('button', { name: 'Enregistrer mon mot de passe' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('plus difficile');
});

test('un lien expiré donne accès à une nouvelle demande', async () => {
  fragment();
  server.use(
    http.post('*/api/v1/session/password/check', () =>
      HttpResponse.json({ code: 'TOKEN_INVALID', detail: 'Ce lien est invalide ou a expiré.' }, { status: 410 }),
    ),
  );
  render(
    <BrowserRouter>
      <PasswordPage />
    </BrowserRouter>,
  );
  expect(await screen.findByRole('alert')).toHaveTextContent('expiré');
  expect(screen.getByRole('link', { name: 'Demander un nouveau lien' })).toHaveAttribute(
    'href',
    '/mot-de-passe-oublie',
  );
});

test('la demande de récupération ne confirme pas l’existence du compte', async () => {
  server.use(http.post('*/api/v1/session/password/forgot', () => new HttpResponse(null, { status: 202 })));
  render(
    <BrowserRouter>
      <ForgotPage />
    </BrowserRouter>,
  );
  const user = userEvent.setup();
  await user.type(screen.getByLabelText('Adresse e-mail'), 'inconnue@stageensa.example');
  await user.click(screen.getByRole('button', { name: 'Recevoir le lien' }));
  expect(await screen.findByRole('status')).toHaveTextContent('Si un compte actif');
});

function ConnectedProfile() {
  const { me } = useSession();
  return me ? <AccountProfile /> : null;
}

test('le profil vérifie le secret actuel et efface les champs après enregistrement', async () => {
  server.use(
    http.get('*/api/v1/session/me', () =>
      HttpResponse.json({
        authenticated: true,
        id: 11,
        role: 'ENSEIGNANT',
        fullName: 'Enseignant fictif',
      }),
    ),
    http.put('*/api/v1/me/password', () => new HttpResponse(null, { status: 204 })),
  );
  render(
    <BrowserRouter>
      <SessionProvider>
        <ConnectedProfile />
      </SessionProvider>
    </BrowserRouter>,
  );
  const user = userEvent.setup();
  const current = await screen.findByLabelText('Mot de passe actuel');
  const next = screen.getByLabelText('Nouveau mot de passe');
  expect(current).toHaveAttribute('autocomplete', 'current-password');
  await user.type(current, crypto.getRandomValues(new Uint32Array(4)).join('-'));
  await user.type(next, crypto.getRandomValues(new Uint32Array(4)).join('-'));
  await user.click(screen.getByRole('button', { name: 'Changer mon mot de passe' }));
  expect(await screen.findByText(/Mot de passe modifié/)).toBeVisible();
  expect(current).toHaveValue('');
  expect(next).toHaveValue('');
});

test('une vérification transitoire peut être relancée et la réinitialisation réussit', async () => {
  fragment();
  server.use(
    http.post('*/api/v1/session/password/check', () => new HttpResponse(null, { status: 503 }), { once: true }),
    http.post('*/api/v1/session/password/check', () =>
      HttpResponse.json({ purpose: 'RESET', maskedEmail: 'a***@stageensa.example' }),
    ),
    http.post('*/api/v1/session/password/set', () => new HttpResponse(null, { status: 204 })),
  );
  render(
    <BrowserRouter>
      <PasswordPage />
    </BrowserRouter>,
  );
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Réessayer' }));
  const field = await screen.findByLabelText('Nouveau mot de passe');
  await user.type(field, crypto.getRandomValues(new Uint32Array(5)).join('-'));
  await user.click(screen.getByRole('button', { name: 'Enregistrer mon mot de passe' }));
  expect(await screen.findByRole('heading', { name: 'Mot de passe enregistré' })).toBeVisible();
  expect(screen.queryByLabelText('Nouveau mot de passe')).not.toBeInTheDocument();
});

test('l’indicateur textuel explique la longueur maximale en octets', () => {
  render(<Strength value={'é'.repeat(37)} />);
  expect(screen.getByRole('status')).toHaveTextContent('72 octets');
});

test('enregistrer le profil étudiant ne transmet aucun champ de sécurité', async () => {
  let profileFields: string[] = [];
  server.use(
    http.get('*/api/v1/session/me', () =>
      HttpResponse.json({
        authenticated: true,
        id: 19,
        role: 'ETUDIANT',
        fullName: 'Profil fictif',
        email: 'profil@stageensa.example',
        student: { level: 3, programLabel: 'Informatique' },
      }),
    ),
    http.get('*/api/v1/me/profile', () =>
      HttpResponse.json({ phone: null, universityEmail: null, cin: null, apogeeCode: null, photoVersion: null }),
    ),
    http.put('*/api/v1/me/profile', async ({ request }) => {
      profileFields = Object.keys((await request.json()) as Record<string, unknown>).sort();
      return new HttpResponse(null, { status: 204 });
    }),
  );
  render(
    <BrowserRouter>
      <SessionProvider>
        <AnnounceProvider>
          <ConnectedProfile />
        </AnnounceProvider>
      </SessionProvider>
    </BrowserRouter>,
  );
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { name: 'Sécurité' })).toBeVisible();
  await user.type(screen.getByLabelText('Nouveau mot de passe'), crypto.getRandomValues(new Uint32Array(4)).join('-'));
  await user.type(await screen.findByLabelText('Compétences'), 'Java');
  await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
  expect(await screen.findByText('Profil enregistré.')).toBeVisible();
  expect(profileFields).toEqual(['apogeeCode', 'cin', 'fullName', 'links', 'phone', 'skills', 'universityEmail']);
});
