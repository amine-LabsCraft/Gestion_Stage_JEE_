import { expect, test, type Page } from '@playwright/test';
import { ACCOUNTS, axe, expectNoHorizontalScroll, login } from './demo';

/**
 * Parcours de décision. Aucune écriture n’atteint le serveur : toute requête de modification est relevée puis
 * reçoit une réponse simulée. Les cas marqués « simulé » ne prouvent que le comportement de l’interface.
 */
type Reply = { status: number; json?: unknown };
type Row = { id: number; status: string; studentName: string; yearArchived?: boolean };

const PHONE = { width: 360, height: 800 };

async function interceptWrites(page: Page, reply: Reply = { status: 204 }) {
  const writes: string[] = [];
  await page.route('**/api/v1/**', async (route) => {
    const request = route.request();
    if (request.method() === 'GET') return route.fallback();
    writes.push(`${request.method()} ${new URL(request.url()).pathname.replace('/api/v1', '')}`);
    return route.fulfill(reply);
  });
  return writes;
}

const get = <T>(page: Page, path: string): Promise<T> =>
  page.evaluate((p) => fetch(`/api/v1${p}`).then((r) => r.json()), path);

async function firstWith(page: Page, path: string, status: string): Promise<Row> {
  const row = (await get<Row[]>(page, path)).find((r) => r.status === status);
  expect(row, `jeu de démonstration : ${status} dans ${path}`).toBeTruthy();
  return row!;
}

const top = async (page: Page, name: string | RegExp, role: 'heading' | 'link' | 'button') =>
  (await page.getByRole(role, { name }).first().boundingBox())!.y;

test('entreprise · recherche sans accent, dossier avant la décision et retour avec les mêmes critères', async ({
  page,
}) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.entreprise);
  await page.goto('/entreprise/candidatures?status=EN_EXAMEN');
  await page.getByLabel('Rechercher une candidature').fill('ines');
  await expect(page.getByRole('status').filter({ hasText: /^1 candidature$/ })).toBeVisible();
  const list = page.url();
  expect(list).toContain('q=ines');

  await page.getByRole('link', { name: 'Inès Rahmouni' }).press('Enter');
  await expect(page.getByRole('heading', { level: 1, name: 'Inès Rahmouni' })).toBeVisible();
  expect(await top(page, /CV/, 'link')).toBeLessThan(await top(page, 'Fixer un entretien', 'heading'));
  expect(await top(page, 'Fixer un entretien', 'heading')).toBeLessThan(await top(page, 'Décision', 'heading'));

  // RG18 : aucune réponse n’est proposée avant l’entretien, le serveur la refuserait.
  await expect(page.getByRole('button', { name: 'Accepter' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Refuser' })).toHaveCount(0);

  await page.getByRole('link', { name: 'Fixer un entretien' }).press('Enter');
  await expect(page.getByRole('heading', { name: 'Fixer un entretien' })).toBeFocused();
  await expectNoHorizontalScroll(page);
  expect(await axe(page)).toEqual([]);
  await page.getByRole('main').getByRole('link', { name: '← Candidatures' }).click();
  await expect(page).toHaveURL(list);

  await page.getByLabel('Rechercher une candidature').fill('zzz');
  await page.getByRole('button', { name: 'Effacer les critères' }).click();
  await expect(page).toHaveURL(/\/entreprise\/candidatures$/);
});

test('entreprise · décision annulée sans envoi, puis refus simulé avec motif conservé', async ({ page }) => {
  await login(page, ACCOUNTS.entreprise);
  const { id } = await firstWith(page, '/company/applications', 'EN_EXAMEN');
  // État simulé : aucune candidature du jeu de démonstration de cette entreprise n’est à l’étape de l’entretien.
  await page.route(`**/api/v1/applications/${id}`, async (route) => {
    const response = await route.fetch();
    await route.fulfill({
      response,
      json: {
        ...(await response.json()),
        status: 'ENTRETIEN',
        interviewAt: '2027-01-12T09:00:00Z',
        interviewLocation: 'Salle Atlas',
      },
    });
  });
  const writes = await interceptWrites(page, {
    status: 400,
    json: {
      detail: 'Le motif du refus est obligatoire.',
      fieldErrors: [{ field: 'reason', message: 'Le motif du refus est obligatoire.' }],
    },
  });
  await page.goto(`/entreprise/candidatures/${id}`);
  // Le lieu actuel est repris : une nouvelle date ne l’efface pas.
  await expect(page.getByLabel('Lieu', { exact: true })).toHaveValue('Salle Atlas');

  const dialog = page.getByRole('dialog');
  for (const name of ['Accepter', 'Refuser']) {
    const button = page.getByRole('button', { name, exact: true });
    await button.press('Enter');
    await expect(dialog).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
    await expect(button).toBeFocused();
  }
  expect(writes, 'aucune écriture après annulation').toEqual([]);

  await page.getByRole('button', { name: 'Refuser', exact: true }).click();
  const reason = dialog.getByLabel('Motif du refus');
  await reason.fill('Profil éloigné du sujet');
  await dialog.getByRole('button', { name: 'Refuser' }).click();
  await expect(reason).toHaveAttribute('aria-invalid', 'true');
  await expect(reason).toHaveValue('Profil éloigné du sujet');
  expect(writes).toEqual([`POST /applications/${id}/reject`]);
  await page.keyboard.press('Escape');
  await expect(page.getByRole('alert')).toHaveCount(0);
});

test('entreprise · convention incomplète : chaque information manquante mène à son champ', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, 'rh@phosphore.stageensa.example');
  await page.goto('/entreprise/conventions?q=imane');
  await page.getByRole('link', { name: /Imane Sqalli/ }).click();
  const url = page.url();
  await expect(page.getByRole('button', { name: 'Soumettre à la coordination' })).toBeDisabled();
  await page.getByRole('link', { name: 'Tuteur en entreprise · à renseigner' }).press('Enter');
  await expect(page.getByLabel('Tuteur en entreprise')).toBeFocused();
  await page.getByRole('link', { name: 'Missions · à renseigner' }).press('Enter');
  await expect(page.getByLabel('Missions')).toBeFocused();
  await expect(page, 'l’adresse reste celle du dossier').toHaveURL(url);
  await page.getByRole('main').getByRole('link', { name: '← Conventions' }).click();
  await expect(page).toHaveURL(/\/entreprise\/conventions\?q=imane$/);
});

test('entreprise · tuteurs indisponibles (simulé) : l’échec est annoncé et la reprise fonctionne', async ({ page }) => {
  await login(page, 'rh@phosphore.stageensa.example');
  const { id } = await firstWith(page, '/agreements', 'BROUILLON');
  let down = true;
  await page.route('**/api/v1/company/members', (route) =>
    down ? route.fulfill({ status: 503, json: { detail: 'Service indisponible.' } }) : route.fallback(),
  );
  await page.goto(`/entreprise/conventions/${id}`);
  const alert = page.getByRole('alert').filter({ hasText: 'liste des tuteurs' });
  await expect(alert).toBeVisible();
  down = false;
  await alert.getByRole('button', { name: 'Réessayer' }).click();
  await expect(alert).toHaveCount(0);
  await expect(page.getByLabel('Tuteur en entreprise').locator('option')).not.toHaveCount(1);
});

test('coordination · convention lue avant décision, conflit simulé et motif conservé', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.coordinatrice);
  const { id } = await firstWith(page, '/agreements', 'A_VALIDER');
  const writes = await interceptWrites(page, {
    status: 409,
    json: { detail: 'Cette convention a déjà été traitée.', code: 'INVALID_TRANSITION' },
  });
  await page.goto(`/coordination/conventions/${id}`);
  await expect(page.getByRole('heading', { name: 'Valider la convention' })).toBeVisible();
  expect(await top(page, 'Convention', 'heading')).toBeLessThan(await top(page, 'Valider la convention', 'heading'));
  await page.getByRole('link', { name: 'Valider la convention' }).press('Enter');
  await expect(page.getByRole('heading', { name: 'Valider la convention' })).toBeFocused();
  const reason = page.getByLabel('Motif en cas de refus');
  await reason.fill('Missions à préciser');
  expect(writes).toEqual([]);
  await page.getByRole('button', { name: 'Refuser', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('déjà été traitée');
  await expect(reason).toHaveValue('Missions à préciser');
  expect(writes).toHaveLength(1);
  expect(await axe(page)).toEqual([]);
});

test('coordination · validations : totaux par file, description avant la décision et motif relié', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.coordinatrice);
  const writes = await interceptWrites(page, {
    status: 400,
    json: { detail: 'Motif requis.', fieldErrors: [{ field: 'reason', message: 'Le motif est obligatoire.' }] },
  });
  await page.goto('/coordination/validations');
  await page.getByRole('link', { name: /^Entreprises \(\d+\)$/ }).press('Enter');
  const companies = page.getByRole('article', { name: 'Entreprises à valider' });
  await expect(companies).toBeFocused();
  await companies.getByRole('button', { name: 'Refuser' }).first().click();
  await expect(companies.getByLabel('Motif en cas de refus').first()).toHaveAttribute('aria-invalid', 'true');
  expect(writes).toHaveLength(1);

  const [offer] = await get<{ items: { id: number; title: string }[] }>(
    page,
    '/coordination/offers/pending-decisions?page=0&size=20',
  ).then((r) => r.items);
  await page.getByRole('link', { name: offer.title }).click();
  await expect(page.getByRole('heading', { name: 'Décision', exact: true })).toBeVisible();
  expect(await top(page, 'Description', 'heading')).toBeLessThan(await top(page, 'Décision', 'heading'));
  await page.getByRole('link', { name: 'Aller à la décision' }).press('Enter');
  await expect(page.getByRole('heading', { name: 'Décision', exact: true })).toBeFocused();
  expect(writes).toHaveLength(1);
  expect(await axe(page)).toEqual([]);
});

test('coordination · comptes paginés au clavier, critères conservés puis effacés', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/comptes');
  const results = page.getByRole('article', { name: 'Résultats des comptes' });
  const rows = results.locator('tbody tr');
  await expect(rows).toHaveCount(10);
  const first = await rows.first().innerText();
  await page.getByRole('button', { name: 'Suivante' }).press('Enter');
  await expect(page).toHaveURL(/page=1&size=10/);
  await expect(results).toBeFocused();
  await expect(rows.first()).not.toHaveText(first);
  await page.reload();
  await expect(page.getByText(/^Page 2 sur \d+$/)).toBeVisible();

  await page.getByLabel('Rôle').selectOption('ENSEIGNANT');
  await expect(page).not.toHaveURL(/page=/);
  await expect(rows.filter({ hasText: /Étudiant|Entreprise/ })).toHaveCount(0);
  await page.getByRole('button', { name: 'Désactiver' }).first().click();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('button', { name: 'Désactiver' }).first()).toBeFocused();

  await page.getByLabel('Recherche').fill('introuvable-zz');
  await page.getByRole('button', { name: 'Rechercher' }).click();
  await page.getByRole('button', { name: 'Effacer les critères' }).click();
  await expect(rows).toHaveCount(10);
  await expect(page.getByLabel('Recherche')).toHaveValue('');

  // Les liens enregistrés avant le choix de la taille gardent leurs 20 lignes.
  await page.goto('/coordination/comptes?page=1');
  await expect(rows).toHaveCount(20);
  await expectNoHorizontalScroll(page);
});

test('coordination · liste rechargée pendant un dialogue (retard simulé) : le focus revient au contenu', async ({
  page,
}) => {
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/comptes?page=1&size=10');
  await expect(page.locator('tbody tr')).toHaveCount(10);
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route('**/api/v1/coordination/accounts*', async (route) => {
    await held;
    await route.fallback();
  });
  await page.getByLabel('Rôle').selectOption('ENSEIGNANT');
  const button = page.getByRole('button', { name: 'Désactiver' }).first();
  const row = await button.getAttribute('aria-describedby');
  await button.click();
  await expect(page.getByRole('dialog')).toBeVisible();
  release();
  await expect(page.locator(`#${row}`)).toHaveCount(0);
  await page.keyboard.press('Escape');
  await expect(page.getByRole('main')).toBeFocused();
});

test('coordination · invitation atteinte même si la liste arrive après (retard simulé)', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.coordinatrice);
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route('**/api/v1/coordination/accounts*', async (route) => {
    await held;
    await route.fallback();
  });
  await page.goto('/coordination/comptes');
  await page.getByRole('link', { name: 'Inviter un enseignant' }).press('Enter');
  release();
  await expect(page.locator('tbody tr')).toHaveCount(10);
  await expect(page.getByLabel('Nom complet')).toBeInViewport();
  await page.keyboard.press('Tab');
  await expect(page.getByLabel('Nom complet')).toBeFocused();
});

test('coordination · conventions : même liste au retour et critères effacés sans changer de filière', async ({
  page,
}) => {
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/conventions?filiere=IID&status=A_VALIDER&q=mehdi');
  const list = page.url();
  await page.getByRole('link', { name: 'Mehdi Alaoui' }).click();
  await page.getByRole('link', { name: 'Encadrement', exact: true }).click();
  await page.getByRole('main').getByRole('link', { name: '← Conventions' }).click();
  await expect(page).toHaveURL(list);
  await page.getByRole('searchbox').fill('zzz');
  await page.getByRole('button', { name: 'Effacer les critères' }).click();
  await expect(page).toHaveURL(/filiere=IID/);
  await expect(page).not.toHaveURL(/status=|q=/);
});

test('coordination · paramètre refusé (simulé) : l’erreur mène au champ, la saisie reste', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  await page.route('**/api/v1/coordination/years/*/parameters', (route) =>
    route.request().method() === 'GET'
      ? route.fallback()
      : route.fulfill({
          status: 400,
          json: {
            detail: 'Paramètres refusés.',
            fieldErrors: [{ field: 'grade.juryWeight', message: 'La somme des pondérations doit valoir 100.' }],
          },
        }),
  );
  await page.goto('/coordination/annees');
  const weight = page.getByLabel(/Pondération de la moyenne du jury/);
  await weight.fill('70');
  await page.getByRole('button', { name: 'Enregistrer les paramètres' }).click();
  await page
    .getByRole('alert')
    .getByRole('link', { name: /pondérations/ })
    .click();
  await expect(weight).toBeFocused();
  await expect(weight).toHaveValue('70');
  await expect(weight).toHaveAttribute('aria-invalid', 'true');
  expect(await axe(page)).toEqual([]);
});

test('coordination · historique lisible, filtre vide expliqué et effacé', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/historique');
  await expect(page.getByRole('table')).toContainText(/CONVENTION_|OFFRE_|CANDIDATURE_/);
  await page.goto('/coordination/historique?action=CODE_ABSENT');
  await expect(page.getByText('Aucun événement « CODE_ABSENT » pour cette année.')).toBeVisible();
  await page.getByRole('button', { name: 'Afficher toutes les actions' }).click();
  await expect(page).not.toHaveURL(/action=/);
  await expect(page.getByRole('table')).toBeVisible();
});

test('coordination · année archivée : dossier consultable sans décision possible', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  const years = await get<{ id: number; current: boolean }[]>(page, '/coordination/years');
  const archived = years.find((y) => !y.current)!;
  const [row] = await get<Row[]>(page, `/agreements?yearId=${archived.id}`);
  await page.goto(`/coordination/conventions/${row.id}`);
  await expect(page.getByText('Année archivée : dossier en lecture seule.')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Encadrement' })).toHaveCount(0);
  await expect(page.getByRole('main').getByRole('button')).toHaveCount(0);
});

test('jury · composition, président et étape suivante annoncés sans envoi', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.coordinatrice);
  const writes = await interceptWrites(page);
  await page.goto('/coordination/soutenances');
  await page.getByRole('link', { name: 'Constituer le jury' }).first().click();
  const form = page.getByRole('form', { name: 'Composition du jury' });
  const summary = form.getByRole('status');
  const save = form.getByRole('button', { name: 'Enregistrer le jury' });
  await expect(summary).toContainText('Choisissez encore 2 enseignants.');
  for (let i = 0; i < 2; i++) await form.locator('input[type=checkbox]:not(:checked)').first().press('Space');
  await expect(summary).toContainText('Désignez le président.');
  await expect(save).toBeDisabled();
  await form.getByRole('radio').first().press('Space');
  await expect(summary).toContainText('Le jury peut être enregistré.');
  await expect(summary).toContainText('· président');
  await expect(save).toBeEnabled();
  expect(writes).toEqual([]);
  expect(await axe(page)).toEqual([]);
});

test('étudiant · confirmation d’un stage annulée : échéance relue, aucun envoi', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await login(page, ACCOUNTS.amine);
  const writes = await interceptWrites(page);
  await page.goto('/etudiant/candidatures');
  const confirm = page.getByRole('button', { name: 'Confirmer ce stage' }).first();
  await expect(confirm).toHaveAccessibleDescription(/\S/);
  await confirm.press('Enter');
  await expect(page.getByRole('dialog')).toContainText('À confirmer avant le');
  await page.keyboard.press('Escape');
  await expect(confirm).toBeFocused();
  expect(writes).toEqual([]);
});

test('session expirée pendant une décision (simulée) : retour à la connexion', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  const { id } = await firstWith(page, '/agreements', 'A_VALIDER');
  await page.goto(`/coordination/conventions/${id}`);
  await interceptWrites(page, { status: 401, json: { detail: 'Session expirée.' } });
  await page.getByRole('button', { name: 'Valider', exact: true }).click();
  await expect(page).toHaveURL(/\/connexion/);
  await expect(page.getByLabel('Adresse e-mail')).toBeVisible();
});

for (const [width, height] of [
  [360, 800],
  [1366, 768],
]) {
  test(`assistant · ouverture et fermeture au clavier, commandes dégagées · ${width} px`, async ({ page }) => {
    await page.setViewportSize({ width, height });
    await login(page, ACCOUNTS.coordinatrice);
    const { id } = await firstWith(page, '/agreements', 'A_VALIDER');
    await page.goto(`/coordination/conventions/${id}`);
    const launcher = page.getByRole('button', { name: 'Ouvrir l’assistant StageENSA' });
    await expect(launcher).toBeVisible();
    // Chaque commande amenée au centre de l’écran doit recevoir le clic à son point central.
    const covered = await page.getByRole('main').evaluate((main) => {
      const hidden: string[] = [];
      for (const el of main.querySelectorAll<HTMLElement>('a[href], button, input, select, textarea')) {
        if (!el.offsetParent) continue;
        el.scrollIntoView({ block: 'center', behavior: 'instant' });
        const box = el.getBoundingClientRect();
        const hit = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
        if (!hit || (!el.contains(hit) && !hit.contains(el))) hidden.push(el.textContent || el.id);
      }
      return hidden;
    });
    expect(covered).toEqual([]);
    await launcher.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: 'Assistant StageENSA' });
    await expect(dialog).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
    await expect(launcher).toBeFocused();
  });
}

test('textes très longs (simulés) : aucun défilement horizontal à 320 px', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  const long = 'Anticonstitutionnellement'.repeat(4);
  await login(page, ACCOUNTS.amine);
  await page.route('**/api/v1/me/**', async (route) => {
    if (route.request().method() !== 'GET') return route.abort();
    const response = await route.fetch();
    const text = (await response.text()).replace(/"(offerTitle|companyName|title)":"[^"]*"/g, `"$1":"${long}"`);
    return route.fulfill({ response, body: text });
  });
  for (const path of ['/etudiant', '/etudiant/candidatures']) {
    await page.goto(path);
    await expect(page.getByText(long).first()).toBeVisible();
    await expectNoHorizontalScroll(page);
  }
  await page.unrouteAll({ behavior: 'wait' });
  await login(page, ACCOUNTS.coordinatrice);
  await page.route('**/api/v1/**/teachers*', async (route) => {
    const response = await route.fetch();
    const text = (await response.text()).replace(/"fullName":"[^"]*"/g, `"fullName":"${long}"`);
    return route.fulfill({ response, body: text });
  });
  await page.goto('/coordination/soutenances');
  await page.getByRole('link', { name: 'Constituer le jury' }).first().click();
  await expect(page.getByText(long).first()).toBeVisible();
  await expectNoHorizontalScroll(page);
});

test('notifications · lecture au clavier (réponse simulée) : le focus reste sur la notification', async ({ page }) => {
  await login(page, ACCOUNTS.amine);
  const writes = await interceptWrites(page);
  await page.goto('/notifications');
  const button = page.getByRole('button', { name: 'Marquer comme lue' }).first();
  await expect(button).toHaveAccessibleDescription(/\S/);
  await button.press('Enter');
  await expect(page.getByRole('heading', { level: 3 }).first()).toBeFocused();
  expect(writes).toHaveLength(1);
});
