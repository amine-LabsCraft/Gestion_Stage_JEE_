// Convertit docs/uml/rendered/*.svg en PDF vectoriels pour le rapport (Chrome installé, piloté par Playwright).
//   node docs/rapport-latex/outils/convertir_svg.mjs
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import fs from 'node:fs';
import path from 'node:path';

const racine = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../..');
const { chromium } = createRequire(path.join(racine, 'frontend/package.json'))('@playwright/test');
const source = path.join(racine, 'docs/uml/rendered');
const cible = path.join(racine, 'docs/rapport-latex/figures/uml');

const navigateur = await chromium.launch({ channel: 'chrome' });
const page = await navigateur.newPage();
for (const nom of fs.readdirSync(source).filter((f) => f.endsWith('.svg'))) {
  const svg = fs.readFileSync(path.join(source, nom), 'utf8').replace(/<\?xml.*?\?>/, '');
  const [largeur, hauteur] = svg.match(/viewBox="0 0 (\d+) (\d+)"/).slice(1).map(Number);
  await page.setContent(`<style>@page{margin:0;size:${largeur}px ${hauteur}px}body{margin:0}svg{display:block}</style>${svg}`);
  await page.pdf({
    path: path.join(cible, nom.replace('.svg', '.pdf')),
    width: `${largeur}px`,
    height: `${hauteur}px`,
    printBackground: true,
    pageRanges: '1',
  });
}
await navigateur.close();
