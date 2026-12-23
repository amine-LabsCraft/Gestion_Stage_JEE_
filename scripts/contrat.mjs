// Ne neutraliser que les ruptures approuvées, et seulement pendant la transition depuis main.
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
// Téléphone du profil : format imposé là où le texte était libre. Tout autre format reste une rupture.
const phoneFormat = '^\\s*$|^\\s*\\+?[0-9(][0-9 .()-]{7,27}\\s*$';
const phoneBefore = base.components.schemas.StudentProfileUpdate?.properties?.phone;
const phoneAfter = next.components.schemas.ProfileUpdate?.properties?.phone;
if (phoneBefore && !phoneBefore.pattern && phoneAfter?.pattern === phoneFormat) {
  if (!doc.includes('ProfileUpdate.phone')) throw Error('Rupture non déclarée pour ProfileUpdate');
  console.log('Rupture déclarée dans API.md', 'ProfileUpdate.phone');
  phoneBefore.pattern = phoneFormat;
}
writeFileSync(file, JSON.stringify(base));
