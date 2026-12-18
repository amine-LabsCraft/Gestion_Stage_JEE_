// Crée .env à partir de .env.example en générant localement les valeurs secrètes vides.
// Ne remplace jamais un .env existant et n'affiche aucune valeur générée.
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { randomBytes } from 'node:crypto';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const target = join(root, '.env');
if (existsSync(target)) {
  console.log('.env existe déjà : aucune modification.');
  process.exit(0);
}
const secretKeys = new Set([
  'STAGEENSA_DB_PASSWORD',
  'STAGEENSA_MYSQL_ROOT_PASSWORD',
  'STAGEENSA_BOOTSTRAP_COORDINATOR_PASSWORD',
  'STAGEENSA_DEMO_PASSWORD',
]);
const secret = () => randomBytes(18).toString('base64url');
const lines = readFileSync(join(root, '.env.example'), 'utf8').split(/\r?\n/).map((line) => {
  const match = /^([A-Z0-9_]+)=(.*)$/.exec(line);
  if (line === 'STAGEENSA_MAIL_KEY=') return 'STAGEENSA_MAIL_KEY=' + randomBytes(32).toString('base64');
  if (match && secretKeys.has(match[1]) && match[2] === '') return `${match[1]}=${secret()}`;
  return line;
});
writeFileSync(target, lines.join('\n'), { encoding: 'utf8', mode: 0o600 });
console.log('.env créé avec des valeurs locales aléatoires (non affichées).');
