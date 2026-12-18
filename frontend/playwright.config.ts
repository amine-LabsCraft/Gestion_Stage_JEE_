import { defineConfig } from '@playwright/test';

/**
 * Recette de bout en bout sur la base de démonstration (seed P10) : backend en profil demo sur :8080 et Vite
 * sur :5173. Le mot de passe des comptes fictifs vient de STAGEENSA_DEMO_PASSWORD (jamais écrit dans le dépôt).
 * Navigateur : Microsoft Edge installé (aucun téléchargement de navigateur).
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: process.env.STAGEENSA_E2E_URL ?? 'http://127.0.0.1:5173',
    channel: process.env.STAGEENSA_BROWSER || 'msedge',
    locale: 'fr-FR',
    timezoneId: 'Africa/Casablanca',
    // Les traces réseau et DOM peuvent conserver les secrets reçus par Mailpit ou saisis.
    trace: 'off',
  },
  webServer: process.env.STAGEENSA_E2E_URL
    ? undefined
    : {
        command: 'npm run dev',
        url: 'http://127.0.0.1:5173',
        reuseExistingServer: true,
        timeout: 60_000,
      },
});
