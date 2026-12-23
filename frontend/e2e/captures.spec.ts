import { expect, test, type Page } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { ACCOUNTS, login } from './demo';

/**
 * Captures réelles pour le rapport (docs/rapport/captures), sur la base de démonstration fraîchement recréée.
 * Lancement : STAGEENSA_CAPTURES=1 npx playwright test captures
 */
const DIR =
  process.env.STAGEENSA_CAPTURES_DIR || fileURLToPath(new URL('../../docs/rapport/captures', import.meta.url));
test.skip(!process.env.STAGEENSA_CAPTURES, 'Captures du rapport : définir STAGEENSA_CAPTURES=1.');

async function shot(page: Page, name: string, path: string, full = false) {
  await page.goto(path);
  await expect(page.locator('main h1')).toBeVisible();
  await expect(page.locator('[aria-busy="true"]')).toHaveCount(0);
  await page.evaluate(async () => {
    await document.fonts.ready;
    await Promise.all(Array.from(document.images, (image) => image.decode()));
  });
  await page.screenshot({ path: `${DIR}/${name}.png`, fullPage: full });
}

async function defenseOf(page: Page, student: string): Promise<number> {
  const rows = await page.evaluate(() => fetch('/api/v1/defenses').then((r) => r.json()));
  return rows.find((r: { studentName: string }) => r.studentName === student).defenseId;
}

test.use({ viewport: { width: 1440, height: 900 } });

test('captures', async ({ page }) => {
  test.setTimeout(120_000);
  await shot(page, '01-connexion', '/connexion', true);

  await login(page, ACCOUNTS.amine);
  await shot(page, '02-etudiant-dossier', '/etudiant');
  await shot(page, '03-etudiant-catalogue', '/offres');
  await shot(page, '04-etudiant-candidatures', '/etudiant/candidatures');
  await page.getByRole('button', { name: 'Confirmer ce stage' }).last().click();
  await page.screenshot({ path: `${DIR}/05-etudiant-confirmation.png` });
  await page.keyboard.press('Escape');
  await shot(page, '16-profil', '/profil', true);
  await page.setViewportSize({ width: 375, height: 812 });
  await shot(page, '06-mobile-etudiant-dossier', '/etudiant');
  await page.setViewportSize({ width: 1440, height: 900 });

  await login(page, 'rh@phosphore.stageensa.example');
  const rows = await page.evaluate(() => fetch('/api/v1/agreements').then((r) => r.json()));
  const draft = rows.find((r: { status: string }) => r.status === 'BROUILLON');
  await shot(page, '07-entreprise-offres', '/entreprise/offres');
  await shot(page, '08-entreprise-convention', `/entreprise/conventions/${draft.id}`, true);

  await login(page, ACCOUNTS.enseignante);
  await shot(page, '09-enseignant-jurys', '/enseignant/jurys');

  await login(page, ACCOUNTS.coordinatrice);
  await shot(page, '10-coordination-pilotage', '/coordination', true);
  await shot(page, '11-coordination-validations', '/coordination/validations');
  await shot(page, '12-coordination-soutenances', '/coordination/soutenances');
  await shot(page, '13-coordination-pv', `/soutenances/${await defenseOf(page, 'Lina Karim')}`, true);
  await shot(page, '14-coordination-historique', '/coordination/historique');
  await page.setViewportSize({ width: 375, height: 812 });
  await shot(page, '15-mobile-coordination', '/coordination');
});
