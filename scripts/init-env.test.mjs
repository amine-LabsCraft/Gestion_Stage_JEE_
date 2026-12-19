import assert from 'node:assert/strict';
import { test } from 'node:test';
import fs from 'node:fs';
import { syncBuiltinESMExports } from 'node:module';
import { basename, join } from 'node:path';
import { tmpdir } from 'node:os';
import { execFileSync } from 'node:child_process';

// Le générateur lit le modèle réel. Les écritures sont interceptées en mémoire.
test('Première installation avec une clé de file indépendante de 32 octets', async (t) => {
  const exists = fs.existsSync;
  t.mock.method(fs, 'existsSync', (path) => basename(String(path)) === '.env' ? false : exists(path));
  let valid = false;
  t.mock.method(fs, 'writeFileSync', (path, text) => {
    assert.equal(basename(path), '.env');
    const key = /^STAGEENSA_MAIL_KEY=(.*)$/m.exec(text)?.[1] ?? '';
    valid = /^[A-Za-z0-9+/]{43}=$/.test(key) && Buffer.from(key, 'base64').length === 32
      && text.split(key).length === 2;
  });
  syncBuiltinESMExports();
  try {
    await import('./init-env.mjs');
    assert.ok(valid, 'Clé de file absente, répétée ou de taille incorrecte');
  } finally {
    t.mock.restoreAll();
    syncBuiltinESMExports();
  }
});

test('Une configuration locale existante reste intacte', () => {
  const root = fs.mkdtempSync(join(tmpdir(), 'stageensa-init-'));
  const scripts = join(root, 'scripts');
  const entry = join(scripts, 'init-env.mjs');
  const target = join(root, '.env');
  fs.mkdirSync(scripts);
  fs.copyFileSync(new URL('./init-env.mjs', import.meta.url), entry);
  fs.writeFileSync(target, '');
  try {
    execFileSync(process.execPath, [entry], { stdio: 'pipe' });
    assert.equal(fs.statSync(target).size, 0);
  } finally {
    fs.unlinkSync(target);
    fs.unlinkSync(entry);
    fs.rmdirSync(scripts);
    fs.rmdirSync(root);
  }
});
