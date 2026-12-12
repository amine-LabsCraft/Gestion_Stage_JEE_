import AxeBuilder from '@axe-core/playwright';
import { expect, type Page } from '@playwright/test';

/** Comptes fictifs du seed de démonstration (docs/DEMONSTRATION.md). */
export const ACCOUNTS = {
  amine: 'amine.aitali@etu.stageensa.example', // Amine Ait Ali
  etudiant: 'youssef.benali@etu.stageensa.example',
  entreprise: 'rh@atlas.stageensa.example',
  tuteur: 'tuteur@oasis.stageensa.example',
  enseignante: 'fatima.amrani@ens.stageensa.example',
  coordinatrice: 'coord.info@stageensa.example',
} as const;

export function demoPassword(): string {
  const p = process.env.STAGEENSA_DEMO_PASSWORD;
  if (!p) throw new Error('Renseigner STAGEENSA_DEMO_PASSWORD (mot de passe des comptes de démonstration).');
  return p;
}

/** Connexion par l’écran, comme un utilisateur. */
export async function login(page: Page, email: string) {
  await page.goto('/connexion');
  const logout = page.getByRole('button', { name: 'Déconnexion' });
  const field = page.getByLabel('Adresse e-mail');
  const home = page.getByRole('link', { name: 'StageENSA, accueil' });
  await expect(home.or(field)).toBeVisible();
  if (await home.isVisible()) {
    if (!await logout.isVisible()) await page.getByRole('button', { name: 'Menu', exact: true }).click();
    await logout.click();
    await expect(field).toBeVisible();
  }
  await page.getByLabel('Adresse e-mail').fill(email);
  await page.getByLabel('Mot de passe', { exact: true }).fill(demoPassword());
  await page.getByRole('button', { name: 'Se connecter' }).click();
  await expect(home).toBeVisible();
}

/** Audit axe WCAG 2.1 A/AA de la page courante ; renvoie les violations lisibles. */
export async function axe(page: Page) {
  const r = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze();
  return r.violations.map((v) => `${v.id} (${v.impact}) : ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(' ; ')}`);
}

/** Aucune barre de défilement horizontale (hors tableaux défilants). */
export async function expectNoHorizontalScroll(page: Page) {
  const width = await page.evaluate(() => [document.documentElement.scrollWidth, window.innerWidth]);
  expect(width[0], 'largeur de page').toBeLessThanOrEqual(width[1]);
}
