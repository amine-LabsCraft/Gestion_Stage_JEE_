import { randomBytes } from 'node:crypto';
import { expect, type Page } from '@playwright/test';
import { axe } from './demo';

export async function latestMail(page: Page, address: string) {
  const mailbox = process.env.STAGEENSA_MAILPIT_API || 'http://127.0.0.1:8025';
  const search = mailbox + '/api/v1/search?query=' + encodeURIComponent('to:' + address);
  const response = await page.request.get(search);
  const data: { messages: { ID: string }[] } = await response.json();
  return data.messages[0]?.ID || '';
}

export async function completeInvitation(page: Page, address: string, previous: string) {
  const mailbox = process.env.STAGEENSA_MAILPIT_API || 'http://127.0.0.1:8025';
  let id = '';
  await expect
    .poll(
      async () => {
        id = await latestMail(page, address);
        return !!id && id !== previous;
      },
      { timeout: 60000, intervals: [500, 1000, 2000] },
    )
    .toBe(true);
  const response = await page.request.get(mailbox + '/api/v1/message/' + id);
  const message: { Text: string } = await response.json();
  const match = message.Text.match(/\/mot-de-passe#jeton=([\w-]{43})/);
  if (!match) throw Error('Le courriel ne contient aucun lien de définition.');
  const context = await page
    .context()
    .browser()!
    .newContext({ baseURL: new URL(page.url()).origin, locale: 'fr-FR' });
  const candidate = await context.newPage();
  try {
    try {
      await candidate.goto(match[0]);
    } catch {
      throw Error('Impossible d’ouvrir le lien privé de définition du mot de passe.');
    }
    await expect(candidate.getByRole('heading', { name: 'Définir mon mot de passe' })).toBeVisible();
    expect(new URL(candidate.url()).hash.length).toBe(0);
    expect(await axe(candidate)).toEqual([]);
    const directory = process.env.STAGEENSA_VISUAL_DIR;
    if (directory) {
      for (const width of [360, 1440]) {
        for (const mode of ['light', 'dark'] as const) {
          await candidate.setViewportSize({ width, height: 960 });
          await candidate.emulateMedia({ colorScheme: mode, reducedMotion: 'reduce' });
          await candidate.evaluate(() => document.fonts.ready);
          await candidate.screenshot({
            path: `${directory}/invitation-${width}-${mode}.png`,
            fullPage: true,
            animations: 'disabled',
          });
          expect(await axe(candidate)).toEqual([]);
        }
      }
    }
    const password = randomBytes(32).toString('base64url');
    await candidate.getByLabel('Nouveau mot de passe').fill(password);
    await candidate.getByRole('button', { name: 'Enregistrer mon mot de passe' }).click();
    await expect(candidate.getByRole('heading', { name: 'Mot de passe enregistré' })).toBeVisible();
    await candidate.getByRole('link', { name: 'Retour à la connexion' }).click();
    await candidate.getByLabel('Adresse e-mail').fill(address);
    await candidate.getByLabel('Mot de passe', { exact: true }).fill(password);
    await candidate.getByRole('button', { name: 'Se connecter' }).click();
    await expect(candidate.getByRole('link', { name: 'StageENSA, accueil' })).toBeVisible();
    await candidate.getByRole('link', { name: 'Mon profil' }).click();
    await expect(candidate.getByRole('heading', { name: 'Sécurité' })).toBeVisible();
    expect(await axe(candidate)).toEqual([]);
    const next = randomBytes(32).toString('base64url');
    await candidate.getByLabel('Mot de passe actuel').fill(password);
    await candidate.getByLabel('Nouveau mot de passe').fill(next);
    await candidate.getByRole('button', { name: 'Changer mon mot de passe' }).click();
    await expect(candidate.getByText(/Mot de passe modifié/)).toBeVisible();
    await candidate.reload();
    await expect(candidate.getByRole('heading', { name: 'Sécurité' })).toBeVisible();
  } finally {
    await context.close();
  }
}
