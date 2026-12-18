import { execFileSync } from 'node:child_process';
import { readFile } from 'node:fs/promises';
import { check, resolveConfig } from 'prettier';

const paths = (...args) =>
  execFileSync('git', [...args, '-z', '--', '.'], { encoding: 'utf8' })
    .split('\0')
    .filter((file) => /\.(?:ts|tsx|js|mjs|css)$/.test(file));

const files = new Set([
  ...paths('diff', '--relative', '--name-only', '--diff-filter=ACMR', process.env.FORMAT_BASE || 'origin/main'),
  ...paths('ls-files', '--others', '--exclude-standard'),
]);
for (const filepath of files) {
  const options = await resolveConfig(filepath);
  if (!(await check(await readFile(filepath, 'utf8'), { ...options, filepath }))) {
    console.error(filepath);
    process.exitCode = 1;
  }
}
console.log('Prettier — fichiers contrôlés', files.size);
