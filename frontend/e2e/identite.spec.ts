import { expect, test } from '@playwright/test';
import { ACCOUNTS, axe, expectNoHorizontalScroll, login } from './demo';

for (const [width, height] of [
  [320, 640],
  [360, 800],
  [768, 1024],
  [1366, 768],
  [1440, 900],
]) {
  test(`Connexion ENSA · deux logos, aucune photo et action visible · ${width} px`, async ({ page }) => {
    const photos: string[] = [];
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (path.startsWith('/photos/')) photos.push(path);
    });
    await page.setViewportSize({ width, height });
    await page.goto('/connexion');
    await expect(page.getByRole('heading', { level: 1, name: 'Connexion' })).toBeVisible();
    await page.evaluate(() => document.fonts.ready);
    const heading = page.locator('header');
    await expect(heading).toContainText('Université Sultan Moulay Slimane');
    await expect(heading).toContainText('ENSA Khouribga');
    const logos = heading.locator('img');
    await expect(logos).toHaveCount(2);
    for (const [i, src] of ['/universite.jpeg', '/ensa.jpeg'].entries()) {
      await expect(logos.nth(i)).toHaveAttribute('src', src);
      await expect(logos.nth(i)).toBeInViewport({ ratio: 1 });
      await expect.poll(() => logos.nth(i).evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0);
    }
    const submit = page.getByRole('button', { name: 'Se connecter' });
    await expect(submit).toBeInViewport({ ratio: 1 });
    for (const role of ['étudiant', 'entreprise']) {
      await expect(page.getByRole('link', { name: 'Inscription ' + role })).toHaveAttribute(
        'href',
        '/inscription/' + (role === 'étudiant' ? 'etudiant' : role),
      );
    }
    await expectNoHorizontalScroll(page);
    expect(photos).toEqual([]);
    expect(await axe(page)).toEqual([]);
  });
}

test('Connexion au clavier · visibilité du mot de passe et correction après erreur simulée', async ({ page }) => {
  await page.route('**/api/v1/session/login', (route) =>
    route.fulfill({
      status: 400,
      json: { detail: 'Vérifiez votre saisie.', fieldErrors: [{ field: 'email', message: 'Adresse requise.' }] },
    }),
  );
  await page.goto('/connexion');
  const email = page.getByLabel('Adresse e-mail');
  const password = page.getByLabel('Mot de passe', { exact: true });
  await expect(email).toHaveAttribute('autocomplete', 'username');
  await expect(password).toHaveAttribute('autocomplete', 'current-password');
  await email.focus();
  await page.keyboard.press('Tab');
  await expect(password).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Afficher le mot de passe' })).toBeFocused();
  await page.keyboard.press('Space');
  await expect(password).toHaveAttribute('type', 'text');
  await page.keyboard.press('Enter');
  await expect(password).toHaveAttribute('type', 'password');
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Mot de passe oublié ?' })).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('button', { name: 'Se connecter' })).toBeFocused();
  await page.keyboard.press('Enter');
  const alert = page.getByRole('alert');
  await expect(alert).toBeFocused();
  await alert.getByRole('link', { name: /Adresse e-mail/ }).click();
  await expect(email).toBeFocused();
  await expect(email).toHaveAttribute('aria-invalid', 'true');
  expect(await axe(page)).toEqual([]);
});

test('Connexion · coordonnées de l’école, sans accès à l’ENT', async ({ page }) => {
  await page.goto('/connexion');
  const contact = page.getByRole('region', { name: 'Contacter l’école' });
  await expect(contact).toContainText('Bd Béni Amir, BP 77');
  await expect(contact.getByRole('link', { name: '+212 523 49 23 35' })).toHaveAttribute('href', 'tel:+212523492335');
  await expect(contact.getByRole('link', { name: /@usms\.ma$/ })).toHaveAttribute('href', /^mailto:/);
  await expect(page.getByText(/ENT\b|Espace Numérique/)).toHaveCount(0);
});

test('Aucun texte souligné à la place d’un bouton', async ({ page }) => {
  const underlined = () =>
    page
      .locator('a, button')
      .evaluateAll((all) =>
        all
          .filter((e) => getComputedStyle(e).textDecorationLine.includes('underline'))
          .map((e) => e.textContent?.trim()),
      );
  for (const path of ['/connexion', '/mot-de-passe-oublie', '/inscription/etudiant', '/inscription/entreprise']) {
    await page.goto(path);
    await expect(page.locator('h1')).toBeVisible();
    expect(await underlined(), path).toEqual([]);
  }
  await login(page, ACCOUNTS.coordinatrice);
  for (const path of ['/coordination', '/coordination/validations', '/coordination/conventions', '/profil']) {
    await page.goto(path);
    await expect(page.locator('main h2').first()).toBeVisible();
    expect(await underlined(), path).toEqual([]);
  }
});

for (const [role, email] of Object.entries(ACCOUNTS)) {
  test(`Profil · champs personnels et code Apogée réservé aux étudiants · ${role}`, async ({ page }) => {
    await page.setViewportSize({ width: 360, height: 800 });
    await login(page, email);
    await page.goto('/profil');
    for (const name of ['Téléphone', 'Adresse universitaire', 'CIN']) await expect(page.getByLabel(name)).toBeVisible();
    await expect(page.getByText(/^(Ajouter une|Changer la) photo$/)).toBeVisible();
    const student = email.includes('@etu.');
    await expect(page.getByLabel('Code Apogée')).toHaveCount(student ? 1 : 0);
    await expect(page.getByRole('main').getByRole('link', { name: /Accéder à l’ENT/ })).toHaveCount(student ? 1 : 0);
    await expectNoHorizontalScroll(page);
    expect(await axe(page)).toEqual([]);
  });
}

test('Coordination mobile · accès direct aux exports et à l’invitation', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination');
  await page.getByRole('link', { name: 'Exports CSV', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Exports CSV' })).toBeFocused();
  await page.goto('/coordination/comptes');
  const shortcut = page.getByRole('link', { name: 'Inviter un enseignant' });
  await expect(page.getByRole('status').filter({ hasText: /comptes/ })).toBeVisible();
  await expect(shortcut).toBeInViewport();
  await shortcut.click();
  await expect(page.getByRole('heading', { name: 'Créer un compte enseignant' })).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(page.getByLabel('Nom complet')).toBeFocused();
});

test('Étudiant sans stage · suivi identifiable et retour au dossier', async ({ page }) => {
  await login(page, ACCOUNTS.amine);
  for (const [route, title] of [
    ['suivi', 'Suivi de stage'],
    ['convention', 'Convention'],
    ['soutenance', 'Soutenance'],
  ]) {
    await page.goto('/etudiant/' + route);
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible();
    await page.getByRole('link', { name: 'Revenir à mon dossier' }).click();
    await expect(page.getByRole('heading', { name: 'Mon dossier de stage' })).toBeVisible();
  }
});

test('Historique · pagination, retour aux résultats et anciens liens', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/historique');
  const size = page.getByLabel('Événements par page');
  const lines = page.locator('tbody tr');
  await expect(size).toHaveValue('10');
  await expect(lines).toHaveCount(10);
  await page.getByRole('button', { name: 'Suivante' }).click();
  await expect(page.getByText(/Page 2 sur/)).toBeVisible();
  const results = page.getByRole('article', { name: 'Résultats de l’historique' });
  await expect(results).toBeFocused();
  await expect(results).toBeInViewport();
  await expect(lines).toHaveCount(10);
  await size.selectOption('25');
  await expect(page.getByText(/Page 1 sur/)).toBeVisible();
  await expect(lines).toHaveCount(25);
  await expectNoHorizontalScroll(page);
  await page.goto('/coordination/historique?page=1');
  await expect(size).toHaveValue('50');
  await expect(lines).toHaveCount(50);
});

test('Assistant · formulaires dégagés, ouverture et retour du focus sans appel au modèle', async ({ page }) => {
  await login(page, ACCOUNTS.entreprise);
  const launcher = page.getByRole('button', { name: 'Ouvrir l’assistant StageENSA' });
  for (const url of ['/entreprise/equipe', '/entreprise/offres/nouvelle']) {
    await page.goto(url);
    await expect(page.locator('main input').first()).toBeVisible();
    for (const width of [320, 360, 768, 1440]) {
      await page.setViewportSize({ width, height: 810 });
      await expect(launcher).toBeInViewport({ ratio: 1 });
      await expectNoHorizontalScroll(page);
      if (width < 1024) {
        const bounds = await launcher.boundingBox();
        const main = await page.getByRole('main').boundingBox();
        expect(bounds!.y + bounds!.height).toBeLessThanOrEqual(main!.y);
      }
      await launcher.click();
      await expect(page.getByRole('dialog', { name: 'Assistant StageENSA' })).toBeVisible();
      await expect(page.getByLabel('Votre question')).toBeFocused();
      await page.keyboard.press('Escape');
      await expect(launcher).toBeFocused();
    }
  }
});
