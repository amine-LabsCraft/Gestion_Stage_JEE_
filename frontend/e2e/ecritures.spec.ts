import { expect, test, type Page } from '@playwright/test';
import { ACCOUNTS, demoPassword, login } from './demo';
import { completeInvitation, latestMail } from './invitation';

/**
 * Parcours d'écriture par l'interface sur la base de démonstration. Ils modifient les données fictives :
 * relancer le seed avant une démonstration. Lancement : STAGEENSA_E2E_WRITE=1 npx playwright test ecritures
 */
test.skip(
  !process.env.STAGEENSA_E2E_WRITE,
  'Parcours d’écriture : définir STAGEENSA_E2E_WRITE=1 sur une base démo fraîche.',
);
test.describe.configure({ mode: 'serial' });

/** PDF minimal valide, fictif. */
function pdf(name: string) {
  const body = `%PDF-1.4
1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj
2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj
3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj
trailer<</Root 1 0 R>>
%%EOF`;
  return { name, mimeType: 'application/pdf', buffer: Buffer.from(body) };
}

async function api<T>(page: Page, path: string): Promise<T> {
  return page.evaluate((p) => fetch(`/api/v1${p}`).then((r) => r.json()), path);
}

function local(date: Date, hour: number, minute = 0) {
  const d = new Date(date);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}T${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
}

const inDays = (n: number) => new Date(Date.now() + n * 86_400_000);
const isoDay = (d: Date) => d.toISOString().slice(0, 10);

test('moment 1 : entreprise en attente, validation, soumission et publication de son offre', async ({ page }) => {
  await login(page, 'contact@nova.stageensa.example');
  await page.goto('/entreprise/offres');
  await page.getByRole('link', { name: 'Modélisation de la demande de covoiturage' }).click();
  await expect(page.getByRole('button', { name: 'Soumettre', exact: true })).toBeDisabled();
  await expect(page.getByText('Soumission possible après validation de l’entreprise.')).toBeVisible();

  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/validations');
  await expect(page.getByText('Nova Mobilités')).toBeVisible();
  await page.getByRole('button', { name: 'Valider l’entreprise' }).click();
  await expect(page.getByText('Nova Mobilités validée.')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Valider l’entreprise' })).toHaveCount(0);

  await login(page, 'contact@nova.stageensa.example');
  await page.goto('/entreprise/offres');
  await page.getByRole('link', { name: 'Modélisation de la demande de covoiturage' }).click();
  await page.getByRole('button', { name: 'Soumettre', exact: true }).click();
  await expect(page.getByText('Offre soumise à la coordination.')).toBeVisible();

  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/validations');
  await page.getByRole('link', { name: 'Modélisation de la demande de covoiturage' }).click();
  await page.getByRole('button', { name: 'Approuver' }).click();
  await expect(page.getByText('Offre approuvée.')).toBeVisible();

  await login(page, ACCOUNTS.amine);
  await page.goto('/offres?q=covoiturage');
  await expect(page.getByRole('link', { name: 'Modélisation de la demande de covoiturage' })).toBeVisible();
});

test('offre créée par formulaire, refusée avec motif, motif visible par l’entreprise', async ({ page }) => {
  await login(page, 'rh@argane.stageensa.example');
  await page.goto('/entreprise/offres/nouvelle');
  await page.getByLabel('Intitulé').fill('Tableau de bord des ventes (e2e)');
  await page
    .getByLabel('Description')
    .fill('Concevoir un tableau de bord des ventes à partir de données fictives et le présenter à l’équipe.');
  await page.getByLabel('Type').selectOption('PFE');
  await page.getByLabel('Durée (mois)').fill('4');
  await page.getByLabel('Date de début').fill(isoDay(inDays(80)));
  await page.getByLabel('Date limite de candidature').fill(isoDay(inDays(40)));
  await page.getByLabel('Ville').fill('Agadir');
  await page.getByLabel('Adresse ou site').fill('Site principal');
  await page.getByLabel('Nombre de places').fill('1');
  await page.getByRole('checkbox', { name: /Ingénierie des Données/ }).check();
  await page.getByLabel('Compétences').fill('SQL, Power BI');
  await page.getByRole('button', { name: /Enregistrer/ }).click();
  await expect(page.getByRole('heading', { name: 'Tableau de bord des ventes (e2e)' })).toBeVisible();
  await page.getByRole('button', { name: 'Soumettre', exact: true }).click();
  await expect(page.getByText('Offre soumise à la coordination.')).toBeVisible();

  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/validations');
  await page.getByRole('link', { name: 'Tableau de bord des ventes (e2e)' }).click();
  await page.getByRole('button', { name: 'Refuser' }).click();
  await expect(page.locator('.error-summary')).toBeVisible();
  await page
    .getByLabel('Motif (obligatoire en cas de refus)')
    .fill('Préciser le jeu de données et l’encadrement technique.');
  await page.getByRole('button', { name: 'Refuser' }).click();
  await expect(page.getByText(/Offre refusée/)).toBeVisible();

  await login(page, 'rh@argane.stageensa.example');
  await page.goto('/entreprise/offres');
  await page.getByRole('link', { name: 'Tableau de bord des ventes (e2e)' }).click();
  await expect(page.getByText('Motif du refus : Préciser le jeu de données et l’encadrement technique.')).toBeVisible();
});

test('comptes : création d’un enseignant, désactivation puis réactivation d’un étudiant', async ({
  page,
}, testInfo) => {
  test.setTimeout(100_000);
  const address = `test.recette${testInfo.repeatEachIndex || ''}@ens.stageensa.example`;
  await login(page, ACCOUNTS.coordinatrice);
  await page.goto('/coordination/comptes');
  await page.getByLabel('Nom complet').fill('Pr. Test Recette');
  await page.getByLabel('Adresse e-mail').fill(address);
  await page.getByLabel('Département').fill('Informatique');
  await expect(page.getByLabel('Mot de passe initial')).toHaveCount(0);
  const previous = await latestMail(page, address);
  await page.getByRole('button', { name: 'Créer' }).click();
  await expect(page.getByText(address)).toBeVisible();
  const invitation = page.getByRole('row').filter({ hasText: address });
  await expect(invitation.getByText('Invitation en attente')).toBeVisible();
  await expect(invitation.getByRole('button', { name: /Renvoyer/ })).toBeVisible();
  await completeInvitation(page, address, previous);

  await page.getByRole('searchbox', { name: 'Recherche' }).fill('lamia.tounsi');
  await page.getByRole('button', { name: 'Rechercher' }).click();
  const account = page.getByRole('row').filter({ hasText: 'lamia.tounsi@etu.stageensa.example' });
  await expect(page.getByRole('status').filter({ hasText: /^1 compte$/ })).toBeVisible();
  await account.getByRole('button', { name: 'Désactiver' }).click();
  const confirm = page.getByRole('dialog').filter({ hasText: 'Lamia Tounsi' });
  await confirm.getByRole('button', { name: 'Désactiver' }).click();
  await expect(account.getByText('Désactivé', { exact: true })).toBeVisible();
  await account.getByRole('button', { name: 'Réactiver' }).click();
  await expect(account.getByText('Actif', { exact: true })).toBeVisible();
  await expect(account.getByRole('button', { name: 'Désactiver' })).toBeVisible();
});

for (const email of [ACCOUNTS.etudiant, ACCOUNTS.tuteur]) {
  test(`profil : coordonnées contrôlées, photo ajoutée puis supprimée · ${email.split('@')[0]}`, async ({ page }) => {
    await login(page, email);
    await page.goto('/profil');
    await page.getByLabel('CIN').fill('123');
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByRole('alert')).toContainText('une ou deux lettres suivies de 4 à 7 chiffres');
    await page.getByLabel('CIN').fill('zz 98765');
    await page.getByLabel('Téléphone').fill('+212 600 00 00 08');
    await page.getByLabel('Adresse universitaire').fill('recette@universite.stageensa.example');
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByText(/Profil enregistré/).first()).toBeVisible();
    await page.reload();
    await expect(page.getByLabel('CIN')).toHaveValue('ZZ98765');
    await expect(page.getByLabel('Téléphone')).toHaveValue('+212 600 00 00 08');

    const picture = page.locator('.portrait img');
    await page.locator('#photo-file').setInputFiles('public/assistant/passage-256.png');
    await expect(picture).toBeVisible();
    await expect.poll(() => picture.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBe(320);
    await expect(page.locator('.identity img')).toHaveCount(1);
    await page.getByRole('button', { name: 'Supprimer' }).click();
    await expect(picture).toHaveCount(0);
  });
}

test('étudiant : CV et compétences, puis candidature avec pièces', async ({ page }) => {
  await login(page, ACCOUNTS.etudiant);
  await page.goto('/profil');
  await page.getByLabel('Compétences').fill('Java, Spring Boot, MySQL, React');
  await page.getByRole('button', { name: 'Enregistrer' }).click();
  await expect(page.getByText(/Profil enregistré/).first()).toBeVisible();
  await page.getByLabel(/Déposer un CV|Remplacer le CV/).setInputFiles(pdf('cv-youssef.pdf'));
  await page.getByRole('button', { name: 'Déposer', exact: true }).click();
  await expect(page.getByText(/CV déposé/).first()).toBeVisible();

  await page.goto('/offres?q=Portail');
  await page.getByRole('link', { name: 'Portail RH interne' }).click();
  await page.getByLabel('CV').setInputFiles(pdf('cv.pdf'));
  await page.getByLabel('Lettre de motivation').setInputFiles(pdf('lettre.pdf'));
  await page.getByLabel('Message à l’entreprise (facultatif)').fill('Candidature de recette e2e.');
  await page.getByRole('button', { name: 'Envoyer' }).click();
  await expect(page.getByText(/Candidature envoyée/).first()).toBeVisible();
});

test('entreprise : examen, entretien passé refusé (RG21), entretien futur puis acceptation', async ({ page }) => {
  await login(page, 'rh@argane.stageensa.example');
  const rows = await api<{ id: number; studentName: string; offerTitle: string }[]>(page, '/company/applications');
  const app = rows.find((r) => r.studentName === 'Youssef Benali' && r.offerTitle === 'Portail RH interne');
  expect(app).toBeTruthy();
  await page.goto(`/entreprise/candidatures/${app!.id}`);
  await page.getByRole('button', { name: 'Mettre en examen' }).click();
  await page.getByLabel('Date et heure (Casablanca)').fill(local(inDays(-1), 10));
  await page.getByLabel('Lien de visioconférence (https)').fill('https://visio.stageensa.example/argane-youssef');
  await page.getByRole('button', { name: 'Enregistrer l’entretien' }).click();
  await expect(page.locator('.error-summary')).toBeVisible();
  await page.getByLabel('Date et heure (Casablanca)').fill(local(inDays(2), 10));
  await page.getByRole('button', { name: 'Enregistrer l’entretien' }).click();
  await expect(page.getByText(/Entretien/).first()).toBeVisible();
  await page.getByRole('button', { name: 'Accepter' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Accepter' }).click();
  await expect(page.getByText(/Acceptée/).first()).toBeVisible();
});

test('convention : dépôt du PDF signé puis rapport commenté', async ({ page }) => {
  await login(page, 'rh@cedre.stageensa.example');
  const list = await api<{ id: number; studentName: string; status: string }[]>(page, '/agreements');
  const sara = list.find((r) => r.studentName === 'Sara Berrada' && r.status === 'VALIDEE');
  expect(sara).toBeTruthy();
  await page.goto(`/entreprise/conventions/${sara!.id}`);
  await page.getByLabel('Convention signée').setInputFiles(pdf('convention-signee.pdf'));
  await page.getByRole('button', { name: 'Déposer le PDF signé' }).click();
  await expect(page.getByText('Signée', { exact: true }).first()).toBeVisible();

  await login(page, 'nour.zahraoui@etu.stageensa.example');
  const mine = await api<{ id: number }[]>(page, '/agreements');
  await page.goto(`/dossiers/${mine[0].id}`);
  await page.getByLabel('Titre', { exact: true }).first().fill('Rapport d’avancement n° 3');
  await page.getByLabel('Rapport', { exact: true }).setInputFiles(pdf('rapport-3.pdf'));
  await page.getByRole('button', { name: 'Déposer', exact: true }).click();
  await expect(page.getByText('Rapport d’avancement n° 3').first()).toBeVisible();

  await login(page, 'mehdi.bennani@ens.stageensa.example');
  await page.goto(`/dossiers/${mine[0].id}`);
  await page.getByLabel('Commenter ce rapport').first().fill('Rapport clair, poursuivre la campagne de mesures.');
  await page.getByRole('button', { name: 'Publier le commentaire' }).first().click();
  await expect(page.getByText('Rapport clair, poursuivre la campagne de mesures.').first()).toBeVisible();
});

test('inscription étudiant, validation des champs et accès au dossier', async ({ page }) => {
  const email = 'inscription-test@etu.stageensa.example';
  await page.goto('/connexion');
  await page.getByRole('link', { name: 'Inscription étudiant' }).click();
  await page.getByLabel('Nom complet').fill('Nora Recette');
  await page.getByLabel('Adresse e-mail').fill(email);
  await page.getByLabel('Mot de passe', { exact: true }).fill(demoPassword());
  await page.getByRole('button', { name: 'Afficher le mot de passe' }).click();
  await expect(page.getByLabel('Mot de passe', { exact: true })).toHaveAttribute('type', 'text');
  await page.getByRole('button', { name: 'Masquer le mot de passe' }).click();
  await page.getByRole('combobox', { name: /^Filière/ }).selectOption('IID');
  await page.getByRole('button', { name: 'Créer mon compte' }).click();
  await expect(page.getByRole('alert')).toBeFocused();
  await page.getByLabel('Numéro d’étudiant').fill('TSTPASS01');
  await page.getByRole('button', { name: 'Créer mon compte' }).click();
  await expect(page.getByRole('heading', { name: 'Compte créé' })).toBeVisible();
  await login(page, email);
  await expect(page.getByRole('heading', { name: 'Mon dossier de stage' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Explorer les offres' })).toBeVisible();
  await expect(page.getByText('Soutenance et résultat')).toHaveCount(0);
});

test('inscription entreprise, accès en attente de validation', async ({ page }) => {
  const email = 'inscription-test@entreprise.stageensa.example';
  await page.goto('/connexion');
  await page.getByRole('link', { name: 'Inscription entreprise' }).click();
  await page.getByLabel('Raison sociale').fill('Atelier Recette Passage');
  await page.getByLabel('Secteur').fill('Ingénierie');
  await page.getByLabel('Ville').fill('Khouribga');
  await page.getByLabel('Nom du responsable').fill('Responsable Recette');
  await page.getByLabel('Adresse e-mail').fill(email);
  await page.getByLabel('Mot de passe', { exact: true }).fill(demoPassword());
  await page.getByRole('button', { name: 'Créer le compte entreprise' }).click();
  await expect(page.getByRole('heading', { name: 'Compte créé' })).toBeVisible();
  await login(page, email);
  await expect(page.getByRole('status').filter({ hasText: 'Entreprise en attente' })).toBeVisible();
});
