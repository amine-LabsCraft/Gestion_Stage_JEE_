import { expect, test } from '@playwright/test';
import { ACCOUNTS, axe, expectNoHorizontalScroll, login } from './demo';

/**
 * Parcours en lecture sur la base de démonstration : ils ne modifient pas les données, sauf la tentative de
 * planification en conflit, refusée par le serveur (aucun effet).
 */
const SCREENS: Record<keyof typeof ACCOUNTS, string[]> = {
  amine: ['/etudiant', '/offres', '/etudiant/candidatures', '/profil', '/notifications'],
  etudiant: ['/etudiant', '/offres?skill=Python'],
  entreprise: ['/entreprise/offres', '/entreprise/candidatures', '/entreprise/conventions', '/entreprise/equipe'],
  tuteur: ['/entreprise/conventions'],
  enseignante: ['/enseignant/encadrements', '/enseignant/jurys', '/enseignant/indisponibilites'],
  coordinatrice: [
    '/coordination',
    '/coordination/validations',
    '/coordination/conventions',
    '/coordination/soutenances',
    '/coordination/comptes',
    '/coordination/annees',
    '/coordination/historique',
  ],
};

for (const [who, paths] of Object.entries(SCREENS) as [keyof typeof ACCOUNTS, string[]][]) {
  test(`${who} : écrans accessibles, sans erreur ni débordement (1440, 768, 720 = zoom 200 %, 375 px)`, async ({
    page,
  }) => {
    const errors: string[] = [];
    page.on('pageerror', (e) => errors.push(e.message));
    page.on('response', (r) => {
      if (r.url().includes('/api/') && r.status() >= 500) errors.push(`${r.status()} ${r.url()}`);
    });
    await login(page, ACCOUNTS[who]);
    for (const viewport of [
      { width: 1440, height: 900 },
      { width: 768, height: 1024 },
      { width: 720, height: 450 },
      { width: 375, height: 812 },
    ]) {
      await page.setViewportSize(viewport);
      for (const path of paths) {
        await page.goto(path);
        await expect(page.locator('main h1')).toBeVisible();
        await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
        await expect(page.getByText('Page introuvable')).toHaveCount(0);
        await expectNoHorizontalScroll(page);
        if (viewport.width === 1440) {
          expect(await axe(page), `axe ${path}`).toEqual([]);
        }
      }
    }
    expect(errors).toEqual([]);
  });
}

test('clavier : lien d’évitement et focus du contenu', async ({ page }) => {
  await login(page, ACCOUNTS.amine);
  await page.goto('/offres');
  await expect(page.locator('main h1')).toBeVisible();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Aller au contenu' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('main')).toBeFocused();
});

test('catalogue : filtres conservés dans l’URL et affichés dans les listes', async ({ page }) => {
  await login(page, ACCOUNTS.etudiant);
  await page.goto('/offres?skill=Python');
  await expect(page.getByRole('combobox', { name: /^Compétence/ })).toHaveValue('Python');
  await expect(page.getByRole('status')).toContainText('offre');
  await page.getByRole('button', { name: 'Réinitialiser la recherche' }).click();
  await expect(page).toHaveURL(/\/offres$/);
});

test('catalogue : Entrée garde le focus, filtres conservés au retour, filtres repliés à 390 px', async ({ page }) => {
  await login(page, ACCOUNTS.etudiant);
  await page.goto('/offres?type=PFE');
  const search = page.getByRole('searchbox');
  await search.fill('données');
  await search.press('Enter');
  await expect(page).toHaveURL(/q=donn%C3%A9es/);
  await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
  await expect(search).toBeFocused();
  await expect(page.getByRole('combobox', { name: /^Type/ })).toHaveValue('PFE');
  await expect(page.getByRole('status')).toHaveText(/\d+ offres? pour cette recherche/);
  await page.getByRole('button', { name: 'Retirer recherche : données' }).click();
  await expect(page).toHaveURL(/\/offres\?type=PFE$/);
  await page.goBack();
  await expect(page.getByRole('searchbox')).toHaveValue('données');

  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/offres?skill=Python&city=Rabat');
  await expect(page.getByRole('searchbox')).toBeVisible();
  const toggle = page.getByRole('button', { name: /^Filtres\s*2 actifs$/ });
  await expect(toggle).toHaveAttribute('aria-expanded', 'false');
  await expect(page.getByRole('combobox', { name: /^Ville/ })).toBeHidden();
  await page.goto('/offres');
  await expect(page.locator('.offer h3 a').first()).toBeInViewport();
  await page.getByRole('button', { name: 'Filtres' }).click();
  await expect(page.getByRole('combobox', { name: /^Ville/ })).toBeVisible();
});

test('dossier d’Amine : quota RG17 et propositions séparés, une seule étape courante', async ({ page }) => {
  await login(page, ACCOUNTS.amine);
  await page.goto('/etudiant');
  await expect(page.locator('main')).toContainText('Amine Ait Ali');
  await expect(page.getByText('1 candidature active sur 5 autorisées.')).toBeVisible();
  await expect(page.getByText(/^2 propositions à confirmer, la première avant le/)).toBeVisible();
  await expect(page.locator('ol.timeline [aria-current="step"]')).toHaveCount(1);
  await expect(page.getByRole('list', { name: 'Propositions à confirmer' }).getByRole('listitem')).toHaveCount(2);
  await expect(page.getByRole('link', { name: 'Comparer mes propositions' })).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  await expect(page.getByRole('link', { name: 'Comparer mes propositions' })).toBeInViewport();
});

test('soutenances : compteurs et filtres d’état de préparation', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/soutenances');
  await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
  await page.getByRole('button', { name: /^Prêtes à planifier/ }).click();
  await expect(page).toHaveURL(/etat=PRETE/);
  // L’adresse change avant le tableau : attendre le filtre appliqué avant de lire les lignes.
  await expect(page.getByRole('button', { name: /^Prêtes à planifier/ })).toHaveAttribute('aria-pressed', 'true');
  for (const cell of await page.locator('td[data-label="Préparation"]').all())
    await expect(cell).toContainText('Prête à planifier');
  await page.getByRole('button', { name: /^Prérequis manquants/ }).click();
  await expect(page.getByRole('button', { name: /^Prérequis manquants/ })).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('td[data-label="Préparation"]').first()).toContainText(/attendu|à constituer|à affecter/);
  await page.getByRole('button', { name: /^Planifiées/ }).click();
  await expect(page.getByRole('button', { name: /^Planifiées/ })).toHaveAttribute('aria-pressed', 'true');
});

test('coordination : un conflit de salle et de juré est refusé et expliqué', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  const rows = await page.evaluate(() => fetch('/api/v1/defenses').then((r) => r.json()));
  const omar = rows.find((r: { studentName: string }) => r.studentName === 'Omar Tahiri');
  const aya = rows.find((r: { studentName: string }) => r.studentName === 'Aya Bennis');
  test.skip(
    !omar?.startsAt || aya?.status !== 'JURY_CONSTITUE',
    'Seed déjà utilisé : relancer le seed de démonstration.',
  );
  const local = await page.evaluate((iso: string) => {
    const p = Object.fromEntries(
      new Intl.DateTimeFormat('en-CA', {
        timeZone: 'Africa/Casablanca',
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
        hourCycle: 'h23',
      })
        .formatToParts(new Date(iso))
        .map((x) => [x.type, x.value]),
    );
    return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}`;
  }, omar.startsAt);
  await page.goto(`/soutenances/${aya.defenseId}`);
  await page.getByLabel('Date et heure de début (Casablanca)').fill(local);
  await page.getByLabel('Salle').selectOption({ label: 'A101 · Salle A101 (30 places)' });
  await page.getByRole('button', { name: 'Vérifier et planifier' }).click();
  await expect(page.getByText('Créneau indisponible.')).toBeVisible();
  await expect(page.getByText(/Salle A101 de/)).toBeVisible();
  await expect(page.getByText(/Pr\. Rachid El Fassi siège dans un autre jury/)).toBeVisible();
});

test('rôles : une entreprise ne voit pas l’espace coordination', async ({ page }) => {
  await login(page, ACCOUNTS.entreprise);
  await page.goto('/coordination');
  await expect(page.getByRole('heading', { name: 'Page introuvable' })).toBeVisible();
  const status = await page.evaluate(() => fetch('/api/v1/coordination/dashboard').then((r) => r.status));
  expect(status).toBe(403);
});

test('session : une connexion dans un autre onglet fait basculer l’onglet ouvert au lieu d’un refus', async ({
  page,
  context,
}) => {
  await login(page, ACCOUNTS.etudiant);
  await page.goto('/etudiant/candidatures');
  await expect(page.getByRole('heading', { name: 'Mes candidatures' })).toBeVisible();

  const other = await context.newPage();
  await login(other, ACCOUNTS.coordinatrice);

  await expect(page).toHaveURL(/\/coordination$/);
  await expect(page.getByRole('heading', { name: 'Pilotage des stages' })).toBeVisible();
  await expect(page.getByText('Action non autorisée pour ce profil.')).toHaveCount(0);
  await other.close();
});

test('menu mobile, retour sur la recherche et déconnexion', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await login(page, ACCOUNTS.amine);
  const menu = page.getByRole('button', { name: 'Menu', exact: true });
  await menu.click();
  await expect(page.getByRole('navigation', { name: 'Navigation principale' })).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(menu).toBeFocused();
  await expect(menu).toHaveAttribute('aria-expanded', 'false');
  await menu.click();
  await page.getByRole('link', { name: 'Offres de stage', exact: true }).click();
  await expect(menu).toHaveAttribute('aria-expanded', 'false');
  await page.getByRole('searchbox').fill('données');
  await page.getByRole('button', { name: 'Rechercher' }).click();
  await expect(page).toHaveURL(/q=donn%C3%A9es/);
  await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
  const list = page.url();
  await page.locator('.offer h3 a').first().click();
  await page.locator('main .back').click();
  await expect(page).toHaveURL(list);
  await expect(page.getByRole('searchbox')).toHaveValue('données');
  await menu.click();
  await page.getByRole('button', { name: 'Déconnexion' }).click();
  await expect(page.getByRole('heading', { name: 'Connexion' })).toBeVisible();
});

test('pilotage : filière et année conservées vers les listes et au retour', async ({ page }) => {
  await login(page, ACCOUNTS.coordinatrice);
  const program = page.getByRole('combobox', { name: /^Filière/ });
  const [programId] = await program.selectOption({ label: 'IID' });
  expect(programId).toMatch(/^\d+$/);
  await expect(program).toHaveValue(programId);
  await expect(page.getByRole('link', { name: 'Voir les soutenances' })).toHaveAttribute(
    'href',
    `/coordination/soutenances?programId=${programId}`,
  );
  const validations = page.getByRole('link', { name: 'Toutes les validations' });
  await expect(validations).toHaveAttribute('href', `/coordination/validations?programId=${programId}`);
  await validations.click();
  await expect(program).toHaveValue(programId);
  await page.locator('main .back').click();
  await expect(program).toHaveValue(programId);
  const year = page.getByRole('combobox', { name: /^Année universitaire/ });
  const archived = await year.locator('option').filter({ hasText: 'archivée' }).first().getAttribute('value');
  await year.selectOption(archived!);
  const conventions = page.getByRole('link', { name: 'Consulter les conventions' });
  await expect(conventions).toHaveAttribute(
    'href',
    `/coordination/conventions?yearId=${archived}&programId=${programId}`,
  );
  await conventions.click();
  await expect(year).toHaveValue(archived!);
  await expect(program).toHaveValue(programId);
  await expect(page.locator('tbody tr').first()).toBeVisible();
  for (const row of await page.locator('tbody tr').all()) await expect(row).toContainText('IID');
  await page.locator('tbody a').first().click();
  await page.locator('main .back').click();
  await expect(year).toHaveValue(archived!);
  await expect(program).toHaveValue(programId);
});

test('entreprise : le compteur d’une offre mène à ses candidatures et le retour conserve l’offre', async ({ page }) => {
  await login(page, ACCOUNTS.entreprise);
  await page.goto('/entreprise/offres');
  const link = page.getByRole('link', { name: /^Voir les candidatures pour/ }).first();
  const count = Number(await link.innerText());
  const title = await link.locator('xpath=ancestor::tr').locator('strong a').innerText();
  await link.click();
  await expect(page).toHaveURL(/candidatures\?offerId=\d+/);
  const list = page.url();
  const rows = page.locator('tbody tr');
  await expect(rows).toHaveCount(count);
  for (const row of await rows.all()) await expect(row.locator('[data-label="Offre"]')).toContainText(title);
  await rows.first().getByRole('link').click();
  await page.locator('main .back').click();
  await expect(page).toHaveURL(list);
  await page.getByRole('link', { name: 'Toutes les offres' }).click();
  await expect(page).toHaveURL(/\/entreprise\/candidatures$/);
});

test('encadrements : rechercher, effacer un résultat vide et revenir au dossier filtré', async ({ page }) => {
  await login(page, ACCOUNTS.enseignante);
  await page.goto('/enseignant/encadrements');
  const name = await page.locator('tbody tr a').first().innerText();
  const search = page.getByRole('searchbox', { name: 'Rechercher un dossier' });
  await search.fill('dossier-inexistant-test');
  await page.getByRole('button', { name: 'Effacer la recherche' }).click();
  await expect(search).toHaveValue('');
  await search.fill(name);
  await page.getByRole('link', { name, exact: true }).first().click();
  await page.locator('main .back').click();
  await expect(search).toHaveValue(name);
  await expect(page.locator('tbody tr a').first()).toHaveText(name);
});

test('notifications : erreur réseau simulée sur un filtre puis réessai réel', async ({ page }) => {
  await login(page, ACCOUNTS.amine);
  await page.goto('/notifications');
  await expect(page.locator('main .item').first()).toBeVisible();
  await page.route('**/api/v1/notifications?limit=100&unreadOnly=true', (route) => route.abort(), { times: 1 });
  await page.getByRole('button', { name: 'Non lues' }).click();
  await expect(page.getByRole('alert')).toContainText('Chargement impossible');
  await expect(page.locator('main .item')).toHaveCount(0);
  await page.getByRole('button', { name: 'Réessayer' }).click();
  await expect(page.locator('main .item').first()).toBeVisible();
  await expect(page.locator('main .item').filter({ hasNotText: 'Nouveau' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Non lues' })).toHaveAttribute('aria-pressed', 'true');
});

test('tuteur : accueil sur les conventions et consultation sans charger les candidatures', async ({ page }) => {
  const requests: string[] = [];
  page.on('request', (request) => {
    if (request.url().includes('/api/v1/company/applications')) requests.push(request.url());
  });
  await login(page, ACCOUNTS.tuteur);
  await expect(page).toHaveURL(/\/entreprise\/conventions$/);
  await expect(page.getByRole('navigation').getByRole('link', { name: 'Candidatures' })).toHaveCount(0);
  await page.getByRole('link', { name: 'Mes offres' }).click();
  await expect(page.getByRole('link', { name: 'Créer une offre' })).toHaveCount(0);
  await page.locator('tbody strong a').first().click();
  await expect(page.getByRole('heading', { name: 'Description' })).toBeVisible();
  await page.goto('/entreprise/candidatures');
  await expect(page.getByRole('heading', { name: 'Page introuvable' })).toBeVisible();
  expect(requests).toEqual([]);
});

test('candidatures : liens PDF et action de retrait lisibles dans la largeur disponible', async ({ page }) => {
  await login(page, ACCOUNTS.amine);
  await page.goto('/etudiant/candidatures');
  const attachments = page.locator('.table .doc-link');
  const withdraw = page.getByRole('button', { name: 'Retirer', exact: true }).first();
  await expect(attachments.first()).toBeVisible();
  await expect(withdraw).toBeVisible();
  for (const width of [1440, 1024, 390, 320]) {
    await page.setViewportSize({ width, height: 844 });
    await expectNoHorizontalScroll(page);
    const heights = await attachments
      .or(withdraw)
      .evaluateAll((nodes) => nodes.map((node) => node.getBoundingClientRect().height));
    expect(Math.max(...heights), `Les libellés courts doivent tenir sur une ligne à ${width}px`).toBeLessThan(50);
    expect(await page.locator('.table-wrap').evaluate((el) => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(1);
  }
});
