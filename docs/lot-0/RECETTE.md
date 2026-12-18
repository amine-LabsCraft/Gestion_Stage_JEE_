# Recette Windows 11 · lot 0

## C0

### 1. Ce qui est fait

Six règles d'architecture, garde de couverture, analyse Java, contrôles du front et des contrats, hooks et squelette de CI. Aucune migration ou modification de route à cette étape.

### 2. Fichiers

backend/pom.xml, ArchitectureTest.java, archunit.properties et son dossier architecture, frontend/package*.json, frontend/scripts/format.mjs, lefthook.yml, .github, .spectral.yaml, scripts/contrat.mjs et scripts/recette-ci.sh. Versions et raisons dans [l'audit](AUDIT.md). Les outils de build et de test restent hors de la livraison navigateur. La CI de démo n'est exécutée que sur main ou la nuit. Les Dockerfiles applicatifs et le durcissement prod sont du ressort de C3–C4.

### 3. Commandes et résultats réels

PowerShell 7, depuis la racine du dépôt, Docker Desktop Linux, JDK 21, Node 22.18 ou 24 et Chrome. Les trois noms Docker doivent être libres. Les bases suivantes sont jetables et réservées à ces essais. Le lanceur de test efface le schéma, le profil demo réinitialise uniquement la base terminée par _demo. Ne jamais réutiliser ces commandes sur une base existante.

```powershell
$ErrorActionPreference='Stop'
foreach ($p in 3391,3392) {
 $env:MYSQL_DATABASE=if ($p -eq 3391) {'verif_lot0_test'} else {'verif_lot0_demo'}
 $env:MYSQL_PASSWORD=[Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
 docker run --rm -d --name "stage-lot0-$p" -p "127.0.0.1:${p}:3306" -e MYSQL_RANDOM_ROOT_PASSWORD=yes -e MYSQL_DATABASE -e MYSQL_USER=verif -e MYSQL_PASSWORD mysql:8.4 --transaction-isolation=READ-COMMITTED --innodb-flush-log-at-trx-commit=2
}
docker run --rm -d --name stage-lot0-mail -p 127.0.0.1:1029:1025 -p 127.0.0.1:8029:8025 -e MP_MAX_MESSAGES=10000 axllent/mailpit:latest
```

Attendre que MySQL accepte les connexions puis initialiser les variables pour chaque terminal de recette. Les clés ci-dessous sont propres aux deux conteneurs éphémères. Pour un déploiement persistant, utiliser une clé indépendante aléatoire fournie par l'exploitant.

```powershell
$ErrorActionPreference='Stop'; $proof=Join-Path $env:TEMP 'stageensa-verification'; New-Item -Force -ItemType Directory $proof | Out-Null
$env:STAGEENSA_DB_HOST='127.0.0.1'; $env:STAGEENSA_TEST_DB_PORT='3391'; $env:STAGEENSA_TEST_DB_NAME='verif_lot0_test'; $env:STAGEENSA_TEST_DB_USER='verif'; $env:STAGEENSA_TEST_DB_PASSWORD=docker exec stage-lot0-3391 printenv MYSQL_PASSWORD
$env:STAGEENSA_DB_PORT='3392'; $env:STAGEENSA_DB_NAME='verif_lot0_demo'; $env:STAGEENSA_DB_USER='verif'; $env:STAGEENSA_DB_PASSWORD=docker exec stage-lot0-3392 printenv MYSQL_PASSWORD
$env:STAGEENSA_DEMO_PASSWORD=[Convert]::ToBase64String([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes('demo'+$env:STAGEENSA_DB_PASSWORD)))
$env:STAGEENSA_MAIL_KEY=[Convert]::ToBase64String([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes('key'+$env:STAGEENSA_DB_PASSWORD)))
$env:STAGEENSA_SMTP_HOST='127.0.0.1'; $env:STAGEENSA_SMTP_PORT='1029'; $env:STAGEENSA_MAILPIT_API='http://127.0.0.1:8029'
$env:STAGEENSA_HTTP_PORT='8089'; $env:STAGEENSA_API='http://127.0.0.1:8089'; $env:STAGEENSA_APP_URL='http://127.0.0.1:5189'; $env:STAGEENSA_E2E_URL=$env:STAGEENSA_APP_URL; $env:STAGEENSA_E2E_WRITE='1'; $env:STAGEENSA_BROWSER='chrome'; $env:STAGEENSA_DEMO_SEED='true'; $env:SPRING_CONFIG_IMPORT='optional:classpath:/lot0-local.properties'
if (!$env:STAGEENSA_TEST_DB_PASSWORD -or !$env:STAGEENSA_DB_PASSWORD) { throw 'Instances absentes' }

@'
import pymysql,os
ids=[]
for s in ['TEST_','']:
 def v(k): return os.environ["STAGEENSA_"+s+"DB_"+k]
 with pymysql.connect(host='127.0.0.1',user=v('USER'),password=v('PASSWORD'),database=v('NAME'),port=int(v('PORT'))) as d:
  c=d.cursor()
  c.execute("select database(),@@server_uuid,@@transaction_isolation,version()")
  t=c.fetchone()
  assert t[0]==('verif_lot0_test' if s else 'verif_lot0_demo') and t[1] not in ids
  print(t)
  ids.append(t[1])
'@ | python -X utf8 -
```

Le précontrôle Python utilise PyMySQL. Attendu, deux UUID distincts et READ-COMMITTED. Sur cette machine, MySQL 8.4.13 a été vérifié sur les ports 3391 et 3392. Gitleaks 8.30.1, actionlint 1.7.12 et oasdiff 1.46.0 doivent être dans PATH. Les exécutables locaux ont été vérifiés contre les SHA-256 des versions GitHub.

```powershell
Push-Location backend
.\mvnw.cmd -B -ntp "-Dtest=ArchitectureTest" test
.\mvnw.cmd -B -ntp clean verify
Pop-Location
Push-Location frontend
npm ci
npm run hooks
npm run lint && npm run typecheck && npm test && npm run build
npm run coverage && npm run format:check && npm run size-limit && npm run knip
Pop-Location
actionlint
gitleaks git --redact --no-banner --log-opts="origin/main..HEAD"
frontend/node_modules/.bin/spectral.cmd lint docs/api/openapi.json
git show origin/main:docs/api/openapi.json | Set-Content -Encoding utf8 "$proof/base.json"
node scripts/contrat.mjs "$proof/base.json"
oasdiff breaking "$proof/base.json" docs/api/openapi.json --fail-on ERR
```

Pour reproduire le témoin, copier uniquement le code du backend dans un emplacement temporaire neuf. Cette commande confirme un échec avant de retirer le service et contrôle ensuite le retour au vert.

```powershell

$trial=Join-Path $proof 'temoin'
New-Item -ItemType Directory -Force $trial | Out-Null
Copy-Item -Path backend/pom.xml,backend/mvnw.cmd,backend/.mvn,backend/src -Destination $trial -Recurse -Force
Push-Location $trial
$temoin="src/main/java/ma/ensa/stageensa/accounts/TemoinService.java"
try {
  Set-Content -LiteralPath $temoin -Value 'package ma.ensa.stageensa.accounts; class TemoinService { java.time.Instant lire() { return java.time.Instant.now(); } }'
  .\mvnw.cmd -B -ntp "-Dtest=ArchitectureTest" test *> "$proof/temoin.log"
  if ($LASTEXITCODE -eq 0 -or !(Select-String -Path "$proof/temoin.log" -Pattern "TemoinService.lire.*Instant.now" -Quiet)) { throw "Le témoin n'a pas déclenché la règle prévue" }
  (Select-String -Path "$proof/temoin.log" -Pattern "TemoinService.lire|BUILD FAILURE|Tests run:").Line | Select-Object -Last 5
} finally { Remove-Item -LiteralPath $temoin }
.\mvnw.cmd -B -ntp "-Dtest=ArchitectureTest" clean test *> "$proof/retrait.log"
(Get-Content "$proof/retrait.log" -Tail 12)
Pop-Location
```

### 4. Critères validés et non vérifiés

Le premier essai a révélé un prédicat ArchUnit non compilable, puis huit dépendances historiques du contrôleur de session. Spotless a détecté des fins de ligne, corrigées avec spotless:apply. La mesure initiale porte sur les lignes exécutables de l'application hors tests, via jacoco.xml. Elle donne 3 596 / 4 887 pour le projet et 1 865 / 2 046 pour les 15 classes *Service. Les planchers sont 0,735829 et 0,911534. Le calcul des services exclut les classes internes. La couverture Vitest concerne les modules chargés par la suite, 282 / 370 lignes (76,21 %), pas toute la SPA.

Sorties locales extraites des journaux du front C0 et de Spectral.

```text
Test Files  6 passed (6)
Tests  18 passed (18)
Duration  14.24s
Size limit: 200 kB
Size:       126.32 kB gzipped
182 problems (0 errors, 182 warnings, 0 infos, 0 hints)
```

### 5. Grille de relecture

RG6, RG48, horloge, transactions et contrats inchangés. Périmètre de contrôle, code de production uniquement pour ArchUnit. Comptage initial 73 tests JUnit historiques + 6 règles. Les avertissements Spectral et l'inventaire knip relèvent du suivi. Le lancement des jobs GitHub, les seuils de charge, ZAP, Lighthouse, PIT et la publication ne sont pas prouvés par un build local.

### 6. Objections et choix mineurs

Le registre de gel ne s'actualise pas pendant verify. Il liste huit références aux interfaces Spring Security de session et de CSRF dans SessionController, trois appels Instant.now dans DemoClock:30 et DemoSeeder:760,909 et le cycle demo → reporting → demo. Les types applicatifs Repository et les nouvelles références Spring restent contrôlés. Les scripts de formatage n'analysent que les changements depuis origin/main et les nouveaux fichiers de code. Le budget size-limit vise l'entrée initiale Vite tant que C7 n'a pas fractionné les routes.

### 7. Prochain point

C1 selon la [spécification dédiée](../specs/invitation.md).

#### Témoin isolé, puis retrait dans la copie

```text
Method <ma.ensa.stageensa.accounts.TemoinService.lire()> calls method <java.time.Instant.now()> in (TemoinService.java:1)
[ERROR] Tests run: 6, Failures: 1, Errors: 0, Skipped: 0
[INFO] BUILD FAILURE
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 7.022 s -- in ma.ensa.stageensa.ArchitectureTest
[INFO] BUILD SUCCESS
```
