// Ne neutraliser que les deux retraits approuvés, et seulement pendant la transition depuis main.
import { readFileSync, writeFileSync } from 'node:fs';
const file = process.argv[2];
const base = JSON.parse(readFileSync(file, 'utf8'));
const next = JSON.parse(readFileSync('docs/api/openapi.json', 'utf8'));
const doc = readFileSync('API.md', 'utf8');
for (const name of ['TeacherCreation', 'TutorCreation']) {
  const before = base.components.schemas[name];
  const after = next.components.schemas[name];
  if (before?.properties?.password && after?.properties && !after.properties.password) {
    if (!doc.includes(name + '.password')) throw Error('Rupture non déclarée pour ' + name);
    console.log('Rupture déclarée dans API.md', name + '.password');
    delete before.properties.password;
    if (before.required) before.required = before.required.filter((field) => field !== 'password');
  }
}
writeFileSync(file, JSON.stringify(base));
