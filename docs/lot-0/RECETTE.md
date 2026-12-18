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
oasdiff breaking "$proof/base.json" docs/api/openapi.json --fail-on WARN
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

Sorties locales extraites des journaux Maven, frontend et Spectral sur C0. Les avertissements de Spectral étaient présents sur le contrat initial.

```text
[INFO] Tests run: 79, Failures: 0, Errors: 0, Skipped: 0
[INFO] All coverage checks have been met.
[INFO] All coverage checks have been met.
[INFO] BugInstance size is 0
[INFO] BUILD SUCCESS
[INFO] Total time:  03:32 min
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

## C1

### 1. Ce qui est fait

L'enseignant et le tuteur choisissent leur mot de passe à partir d'un lien reçu par courriel. La récupération, le changement authentifié et le renvoi sous contrôle de périmètre sont intégrés. Le compte reste global, sans mutation d'une année archivée. V3 introduit les condensats des jetons, la version des identifiants et le suivi des courriels sensibles. La [spécification](../specs/invitation.md) fixe les droits, les délais et les cas limites.

### 2. Fichiers

- Serveur dans accounts (PasswordController, PasswordService, TokenService, PasswordPolicy, RecoveryQueue, Account, AccountService, AccountDtos, AccountQueries), shared/security, shared/notify, configuration, DemoSeeder et V3__account_tokens.sql. La configuration d'une nouvelle installation est générée par scripts/init-env.mjs.
- Client dans features/auth, features/company/Members, features/coordination/Accounts, Layout, App, main et api/types. Les scénarios de navigateur et Mailpit se trouvent dans frontend/e2e.
- [Comparaison OpenAPI](OASDIFF.md), [guide d'exploitation](../RUNBOOK.md), [traçabilité](../TRACABILITE.md) et [galerie](VISUEL.html). Les images strictement identiques partagent un fichier PNG. Le rapport s'ouvre en local sans serveur ni ressource externe.

### 3. Commandes et résultats réels

Réutiliser les conteneurs jetables et le bloc d'initialisation de C0 dans chaque terminal PowerShell 7. La commande de seed ci-dessous ne s'applique qu'à verif_lot0_demo. Ne pas relancer la création des conteneurs entre les terminaux. La clé de test est jetable. Conserver une clé dédiée stable pour un usage persistant.

**Terminal 1 · backend puis démonstration**

```powershell
node --test scripts/init-env.test.mjs
$env:JAVA_TOOL_OPTIONS='-XX:ActiveProcessorCount=2 -XX:+UseSerialGC -Xmx448m'
$env:MAVEN_OPTS='-XX:TieredStopAtLevel=1 -Xmx320m'
Push-Location backend
.\mvnw.cmd -B -ntp spotless:apply clean "-Dtest=ArchitectureTest,PasswordLifecycleIT,PasswordPolicyTest,TokenServiceTest,MailKeyTest,MailDispatcherIT" package
if ($LASTEXITCODE) {throw 'Suite ciblée'}
.\mvnw.cmd -B -ntp spotless:apply clean verify
if ($LASTEXITCODE) {throw 'Vérification Maven'}
$env:SPRING_PROFILES_ACTIVE='demo'
$env:STAGEENSA_DEMO_SEED='true'
java -jar target/stageensa-1.0.0.jar
```

Pour contrôler la migration d'une démo V2 déjà initialisée, choisir une copie isolée et positionner STAGEENSA_DEMO_SEED à false avant ce premier démarrage. La démonstration exécutée ici utilisait une copie du jar hors de target pour libérer le répertoire pendant les mesures. Sur une base vide, attendre le message de fin du seed avant de lancer Playwright.

**Terminal 2 · serveur Vite**

```powershell
Set-Location frontend
npm run dev -- --host 127.0.0.1 --port 5189 --strictPort
```

**Terminal 3 · tests, budget et accessibilité**

```powershell
Push-Location frontend
npm run lint && npm run typecheck && npm test && npm run build
if ($LASTEXITCODE) {throw 'Compilation ou tests'}
npm run size-limit && npm run format:check && npm run coverage && npm run knip
if ($LASTEXITCODE) {throw 'Contrôles du client'}
npm test -- Passwords
npm audit --registry=https://registry.npmjs.org --audit-level=high --json
$env:STAGEENSA_CAPTURES='1'
$env:STAGEENSA_CAPTURES_DIR="$proof/rapport"
$env:STAGEENSA_VISUAL_DIR="$proof/apres"
npm run test:e2e -- --trace off
if ($LASTEXITCODE) {throw 'Parcours de démonstration'}
Get-Content -Raw ../docs/lot-0/controle-cibles.cjs | node -
Pop-Location
```

Le contrôle de taille des cibles demande un lien de récupération au compte de démonstration. À rejouer au maximum trois fois dans l'heure sur une même base. Pour les répétitions du scénario d'invitation, redémarrer d'abord le serveur de **démo jetable** avec le seed, les adresses de test du scénario précédent étant déjà inscrites.

```powershell
Push-Location frontend
npm run test:e2e -- --trace off ecritures --grep "comptes : création" --repeat-each=3
Pop-Location
```

**Contrat et sonde locale**

Répéter les commandes actionlint, gitleaks, Spectral, contrat.mjs et oasdiff du bloc C0 sur la copie OpenAPI régénérée. Le premier appel oasdiff ci-dessous montre la différence brute avant les deux exceptions autorisées. Pour la sonde, Python 3.12 et [Schemathesis 4.36.3](https://schemathesis.readthedocs.io/en/stable/reference/cli/) sont isolés du projet. Les cookies et le jeton CSRF restent en mémoire.

```powershell
git show origin/main:docs/api/openapi.json | Set-Content -Encoding utf8 "$proof/base.json"
oasdiff breaking "$proof/base.json" docs/api/openapi.json --fail-on ERR
node scripts/contrat.mjs "$proof/base.json"
oasdiff breaking "$proof/base.json" docs/api/openapi.json --fail-on WARN
python -m venv "$proof/st-verify"
& "$proof/st-verify/Scripts/python.exe" -m pip install "schemathesis==4.36.3"
& "$proof/st-verify/Scripts/python.exe" -X utf8 scripts/recette-c1.py
```

**Extraits des sorties locales, sans données sensibles**

```text
[INFO] Tests run: 30, Failures: 0, Errors: 0, Skipped: 0
[INFO] Total time:  41.434 s
[INFO] Tests run: 30, Failures: 0, Errors: 0, Skipped: 0
[INFO] Total time:  39.754 s

[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 5.042 s -- in ma.ensa.stageensa.ArchitectureTest
[INFO] Tests run: 15, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 15.29 s -- in ma.ensa.stageensa.PasswordLifecycleIT
[INFO] Tests run: 98, Failures: 0, Errors: 0, Skipped: 0
[INFO] All coverage checks have been met.
[INFO] All coverage checks have been met.
[INFO] Spotless.Java is keeping 24 files clean - 0 needs changes to be clean, 24 were already clean, 0 were skipped because caching determined they were already clean
[INFO] BugInstance size is 0
[INFO] Error size is 0
[INFO] No errors/warnings found
[INFO] BUILD SUCCESS
[INFO] Total time:  02:54 min

Successfully applied 1 migration to schema `verif_lot0_demo`, now at version v3 (execution time 00:00.194s)
Successfully applied 3 migrations to schema `verif_lot0_demo`, now at version v3 (execution time 00:00.414s)
Démo : base verif_lot0_demo recréée en 32502 ms (74 comptes, 28 offres, 71 candidatures, 18 conventions).

# pass 2
# fail 0
# duration_ms 149.4806
Test Files  7 passed (7)
Tests  25 passed (25)
Duration  9.82s
✓ built in 601ms
Size limit: 200 kB
Size:       127.94 kB gzipped
Prettier — fichiers contrôlés 19
All files         |   82.15 |    70.27 |   80.95 |   84.56 |
Passwords.tsx     |     100 |    94.64 |     100 |     100 |
34 passed (1.9m)
3 passed (44.5s)
WCAG 2.2 AA · target-size · 18 contrôles · 0 éléments en violation.

182 problems (0 errors, 182 warnings, 0 infos, 0 hints)
Operations:       6 selected / 96 total
Authentication failed
Missing test data
Schema validation mismatch
24 generated, 24 passed
```

### 4. Critères validés et non vérifiés

| Domaine | Résultat et portée |
|---|---|
| Java 21, Boot 3.5.16 | Deux vérifications complètes à 98 tests sans échec ni test ignoré, en 3 min 06 s et 2 min 54 s. Les onze méthodes demandées de PasswordLifecycleIT sont présentes. S'y ajoutent CSRF, désactivation, renommage et concurrence du profil. Les 30 tests ciblés et 6 règles font partie des 98. |
| JaCoCo | 3 863 / 5 153 lignes du projet (74,97 %) et 2 006 / 2 183 pour 17 classes *Service (91,89 %). Les deux seuils C0 passent. Domaine seul et exhaustivité des transitions non mesurés. |
| Client | ESLint sans avertissement, tsc et Vite réussis. Vitest sur modules chargés, 400 / 473 lignes (84,56 %), dont 100 % des lignes de Passwords.tsx. Les sept tests ciblés passent également à deux reprises hors suite. Le générateur de configuration passe trois fois. |
| Chrome et Mailpit | Trois suites de 34 parcours réussies, dont 30 scénarios existants et 4 combinaisons visuelles. L'invitation a également passé trois répétitions ciblées avec connexion du titulaire puis changement du mot de passe. Pas de trace Playwright contenant le lien privé. |
| Accessibilité | axe WCAG 2.0 et 2.1 A/AA sur les états couverts, règle target-size WCAG 2.2 AA sur neuf écrans aux deux largeurs, vérifiée trois fois. Pas de certification exhaustive au clavier, au lecteur d'écran ou sur tous les navigateurs. |
| Écrans | 24 vues avant sur le code C0, 36 après. Préférences système light et dark émulées. La feuille de style impose une palette claire. Aucun thème sombre distinct validé. |
| Contrat | 86 chemins et 96 opérations. Uniquement les deux retraits prévus de password. Spectral conserve les 182 avertissements de départ. Actionlint réussit localement. |
| Schemathesis | Première sonde sans session limitée à des 401/403. Avec session de coordination et CSRF, 24 cas, trois passages, aucune erreur serveur. Trois avertissements, une opération refusée, une sans donnée existante et trois rejetant souvent les données synthétiques. Validation limitée aux six routes et à l'absence de 5xx. Les scénarios métier reposent sur les tests MySQL et Mailpit. |
| Dépendances | npm audit relève quatre alertes modérées dans la chaîne de développement Spectral, aucune haute ou critique. Knip signale deux outils invoqués hors code client, quatre exports et quatorze types. Ne pas supprimer automatiquement les outils de CI. |
| À vérifier | CI hébergée, profils dev et prod, comparaison statistique des temps de réponse de l'oubli, N+1, restauration, analyse complète des dépendances, Semgrep, Trivy, Lighthouse, ZAP, k6, PIT, Schemathesis sur tout le contrat et assistant Python. Les extensions de C2 et C3 restent à réaliser. |

### 5. Grille de relecture · stageensa-relecteur

| Point | Preuve ou limite |
|---|---|
| F1.3, F1.4, F1.7, RG6 | Contrôle du rôle en service et restriction de la requête de renvoi au créateur initial par filière commune ou à l'entreprise administrée. Test du renvoi intermédiaire, du tiers hors filière et d'un autre responsable. |
| Transitions et concurrence | Une consommation atomique, révocation au changement et à la désactivation, session du titulaire régénérée. Deux régressions reproduites avant correction, restauration de l'ancien secret par une modification concurrente du profil et contrôle du nom périmé après renommage. Tests dédiés verts après verrouillage et relecture. |
| Horloge, transaction et audit RG45 | SchoolTime, expiration contrôlée, événements transactionnels sans lien. Le corps sensible est chiffré puis effacé à l'envoi, la révocation ou l'expiration. Le test de panne du distributeur a conduit à séparer l'erreur cryptographique de l'interruption d'envoi. |
| Secrets et navigateur | Clé absente ou de taille invalide refusée au démarrage. Le générateur corrige le cas d'une installation neuve. Le fragment disparaît avant montage du routeur. Les traces Playwright sont désactivées pour les scénarios sensibles. |
| RG48, notes et réservations | Aucun nouveau chemin d'écriture sur une année, une note ou une réservation. Suites historiques rejouées. Les modifications de sécurité concernent le titulaire du compte global. |

### 6. Objections et choix mineurs

Les trois arbitrages reçus sont appliqués. Durées retenues de 72 h et 60 min. La file de demandes de récupération en mémoire est bornée à 256 et volatile. Une demande peut se perdre en cas de redémarrage ou de saturation avant traitement. La file persistante des **courriels** conserve une enveloppe AES-GCM jusqu'à effacement. Une configuration existante doit recevoir STAGEENSA_MAIL_KEY via l'environnement avant le démarrage. Le script d'initialisation la laisse intacte. Le [guide](../RUNBOOK.md) décrit les conditions de rotation et de retour arrière.

### 7. Prochain point

C2, limitation des tentatives et ordre des contrôles de connexion. Aucune décision prise pour F1.5, D09 ou D11. Aucune publication, étiquette ou demande de fusion.

Pour arrêter la recette, interrompre les deux serveurs de test dans leurs terminaux, puis arrêter uniquement les conteneurs jetables créés ci-dessus.

```powershell
docker stop stage-lot0-3391 stage-lot0-3392 stage-lot0-mail
```
