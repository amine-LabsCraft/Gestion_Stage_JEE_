// Exécuter via l'entrée standard de Node depuis frontend, sur la démo de RECETTE.md.
if (
  process.env.STAGEENSA_E2E_URL !== "http://127.0.0.1:5189" ||
  process.env.STAGEENSA_MAILPIT_API !== "http://127.0.0.1:8029" ||
  process.env.STAGEENSA_DB_NAME !== "verif_lot0_demo" ||
  process.env.STAGEENSA_E2E_WRITE !== "1"
)
  throw Error("Démo de recette requise");
const { chromium } = require("playwright");
const { AxeBuilder } = require("@axe-core/playwright");
(async () => {
  const b = await chromium.launch({ channel: "chrome" });
  let issues = 0,
    total = 0;
  try {
    for (const [account, route, label] of [
      [null, "/connexion", "Connexion"],
      ["coord.info@stageensa.example", "/coordination/comptes", "Comptes"],
      ["rh@atlas.stageensa.example", "/entreprise/equipe", "Tuteurs"],
      ["amine.aitali@etu.stageensa.example", "/profil", "Profil"],
    ]) {
      const context = await b.newContext({
        baseURL: "http://127.0.0.1:5189",
        locale: "fr-FR",
        reducedMotion: "reduce",
      });
      const page = await context.newPage();
      const audit = async (name) => {
        await page.locator("h1").first().waitFor();
        await page.evaluate(() => document.fonts.ready);
        for (const width of [360, 1440]) {
          await page.setViewportSize({ width, height: 960 });
          const a = await new AxeBuilder({ page })
            .withTags(["wcag22aa", "wcag22a"])
            .analyze();
          if (
            ![
              ...a.passes,
              ...a.violations,
              ...a.incomplete,
              ...a.inapplicable,
            ].some((x) => x.id === "target-size")
          )
            throw Error("Règle absente");
          total++;
          for (const item of a.violations) {
            console.log(name, width, item.id, item.nodes.length);
            issues += item.nodes.length;
          }
        }
      };
      await page.goto("/connexion");
      if (account) {
        await page.getByLabel("Adresse e-mail").fill(account);
        await page
          .getByLabel("Mot de passe", { exact: true })
          .fill(process.env.STAGEENSA_DEMO_PASSWORD);
        await page.getByRole("button", { name: "Se connecter" }).click();
        await page.getByRole("link", { name: "StageENSA, accueil" }).waitFor();
        await page.goto(route);
        await (
          label === "Comptes"
            ? page.locator("tbody tr").first()
            : page.getByRole("heading", {
                name: label === "Tuteurs" ? "Ajouter un tuteur" : "Scolarité",
              })
        ).waitFor();
        await audit(label);
      } else {
        await audit("Connexion");
        await page.getByRole("link", { name: "Mot de passe oublié ?" }).click();
        await audit("Oubli");
        const account = "amine.aitali@etu.stageensa.example";
        const url = process.env.STAGEENSA_MAILPIT_API;
        async function latest() {
          let r = await page.request.get(
            url + "/api/v1/search?query=" + encodeURIComponent("to:" + account),
          );
          return (await r.json()).messages[0]?.ID;
        }
        const before = await latest();
        await page.getByLabel("Adresse e-mail").fill(account);
        await page.getByRole("button", { name: "Recevoir le lien" }).click();
        let id;
        for (let i = 0; i < 45; i++) {
          await page.waitForTimeout(1000);
          id = await latest();
          if (id && id !== before) break;
        }
        if (!id || id === before) throw Error("Mailpit");
        const message = await (
          await page.request.get(url + "/api/v1/message/" + id)
        ).json();
        const m = message.Text.match(/\/mot-de-passe#jeton=([\w-]{43})/);
        if (!m) throw Error("Lien");
        await page.goto(m[0]);
        await page
          .locator('input[autocomplete="new-password"]')
          .first()
          .waitFor();
        if (new URL(page.url()).hash) throw Error("Fragment");
        await audit("Définition");
        await page.goto("/mot-de-passe");
        await page.getByText("Demander un nouveau lien").waitFor();
        await audit("Lien invalide");
        for (const name of ["etudiant", "entreprise"]) {
          await page.goto("/inscription/" + name);
          await page.getByLabel("Mot de passe", { exact: true }).waitFor();
          await audit(name);
        }
      }
      await context.close();
    }
    console.log(
      "WCAG 2.2 AA · target-size ·",
      total,
      "contrôles ·",
      issues,
      "éléments en violation.",
    );
    if (issues || total !== 18) process.exitCode = 1;
  } finally {
    await b.close();
  }
})().catch((e) => {
  console.error(e.name, "Contrôle non abouti");
  process.exitCode = 1;
});
