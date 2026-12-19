import { test, expect } from '@playwright/test';
import { ACCOUNTS, axe, expectNoHorizontalScroll, login } from './demo';

const directory = process.env.STAGEENSA_VISUAL_DIR;
if (directory) {
  for (const width of [360, 1440]) {
    for (const mode of ['light', 'dark'] as const) {
      test(`C1 · ${width} · ${mode}`, async ({ page }) => {
        test.setTimeout(150_000);
        await page.setViewportSize({ width, height: 960 });
        await page.emulateMedia({ colorScheme: mode, reducedMotion: 'reduce' });
        async function capture(name: string) {
          await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
          await page.evaluate(() => document.fonts.ready);
          await expectNoHorizontalScroll(page);
          await page.screenshot({
            path: `${directory}/${name}-${width}-${mode}.png`,
            fullPage: true,
            animations: 'disabled',
          });
          expect.soft(await axe(page)).toEqual([]);
        }
        await page.goto('/connexion');
        await capture('connexion');
        if (await page.getByRole('link', { name: 'Mot de passe oublié ?' }).count()) {
          await page.getByRole('link', { name: 'Mot de passe oublié ?' }).click();
          await capture('oubli');
          await page.goto('/mot-de-passe');
          await capture('lien-invalide');
        }
        await page.goto('/inscription/etudiant');
        await expect(page.getByLabel('Mot de passe', { exact: true })).toBeVisible();
        await capture('inscription-etudiant');
        await page.goto('/inscription/entreprise');
        await expect(page.getByLabel('Mot de passe', { exact: true })).toBeVisible();
        await capture('inscription-entreprise');
        await login(page, ACCOUNTS.coordinatrice);
        await page.goto('/coordination/comptes');
        await expect(page.getByLabel('Département')).toBeVisible();
        await expect(page.locator('tbody tr').first()).toBeVisible();
        await capture('comptes');
        await login(page, ACCOUNTS.entreprise);
        await page.goto('/entreprise/equipe');
        await expect(page.getByRole('heading', { name: 'Ajouter un tuteur' })).toBeVisible();
        await capture('equipe');
        await login(page, ACCOUNTS.amine);
        await page.goto('/profil');
        await expect(page.getByRole('heading', { name: 'Scolarité' })).toBeVisible();
        await capture('profil');
      });
    }
  }
}
