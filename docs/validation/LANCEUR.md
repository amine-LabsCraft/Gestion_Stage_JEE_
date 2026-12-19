# Recette du lanceur Windows · 19 décembre 2026

Révision applicative `1fcabde` dans une copie isolée avec espaces dans son chemin. Données fictives, deux instances MySQL distinctes et capture SMTP Mailpit. Aucun essai destructif sur le volume de travail. Les sorties du terminal sont reproduites ci-dessous après masquage. Le mot de passe commun est fourni par le processus pour les essais réels. Un fichier synthétique permet de tester le cas sans variable de processus.

## Utilisation normale

```powershell
.\docs\start-stageensa.ps1
.\docs\start-stageensa.ps1 -Accounts
.\docs\start-stageensa.ps1 -HideAccounts
.\docs\start-stageensa.ps1 -Stop
```

Exécuter les commandes séparément. Le premier lancement affiche les accès dans un terminal privé. Pour une projection, commencer directement par `-HideAccounts` dans un nouveau terminal.

## Scénario isolé

Ces commandes supposent une instance Compose jetable, une base de démo réservée à la recette et des ports libres. **La première commande détruit les essais de la base de démonstration sélectionnée.** Les ports 3391 et 3392 ont servi respectivement à la suite Java et à l'application. Mailpit a utilisé 1029 et 8029. Le lancement du navigateur par défaut a été désactivé pour les essais automatisés. Playwright a ouvert Chrome sur l'interface réelle.

```powershell
.\docs\start-stageensa.ps1 -Seed -ApiPort 8089 -WebPort 5189 -NoBrowser
.\docs\start-stageensa.ps1 -NoBrowser
.\docs\start-stageensa.ps1 -Accounts
.\docs\start-stageensa.ps1 -HideAccounts -NoBrowser
```

### Premier lancement

```text
StageENSA est lancé en mode demo.
==> Pour commencer · 74 comptes fictifs
    Pr. Nadia Berrada | coord.info@stageensa.example | mot de passe ******** | GI, IID | connexion vérifiée
    Pr. Fatima Amrani | fatima.amrani@ens.stageensa.example | mot de passe ******** | Informatique | connexion vérifiée
    Mounia Alaoui | rh@atlas.stageensa.example | mot de passe ******** | Atlas Systèmes | connexion vérifiée
    Driss Benkirane | tuteur@atlas.stageensa.example | mot de passe ******** | Atlas Systèmes | connexion vérifiée
    Walid Hajji | walid.hajji@etu.stageensa.example | mot de passe ******** | IID · niveau 5 | connexion vérifiée
==> Coordination (2)
==> Enseignants (8)
==> Responsables d’entreprise (12)
==> Tuteurs (10)
==> Étudiants (42)
```

Le lancement a pris 46,3 s. Chaque confirmation comprend une connexion avec vérification de l'identité et du profil, puis une déconnexion. Les cinq comptes de départ figurent également dans les groupes, ce qui donne 79 lignes portant le mot de passe commun pour 74 comptes distincts. Exemple de contexte pour un compte en attente de validation de son entreprise.

```text
    Ilham Benslimane | contact@nova.stageensa.example | mot de passe ******** | Nova Mobilités (en attente de validation)
```

### Relance, consultation et projection

| Commande | Temps mesuré | Connexions et déconnexions | Résultat |
|---|---:|---:|---|
| Deuxième lancement | 2,4 s | 5 | Même instance, 74 comptes |
| `-Accounts` | 2,6 s | 5 | Même fichier PID, 74 comptes |
| `-HideAccounts` | 1,2 s | 0 | Aucune identité ni mot de passe |

```text
    OK  StageENSA répond déjà. Instance conservée.
StageENSA est lancé en mode demo.
PID inchangés, 5 sessions par affichage, mode projection sans identité.
Contrôle des secrets · 6 fichiers .run · 2 commandes actives · 0 occurrence(s)
Comptes = 74, tous conformes au schéma à cinq champs
```

Les fichiers de `.run` et les commandes des deux services ont été comparés en mémoire aux valeurs de test en UTF-8 et UTF-16 pour les fichiers. Chaque ligne JSON possède exclusivement les champs `type`, `nom`, `adresse`, `etat` et `contexte`. Le contrôle du domaine et le refus de la base de test sont également exercés par DemoAccountsExporterIT.

## Suites de vérification

```powershell
powershell.exe -NoProfile -File scripts/test-start-stageensa.ps1
pwsh.exe -NoProfile -File scripts/test-start-stageensa.ps1
node --test scripts/init-env.test.mjs
Push-Location backend
.\mvnw.cmd -B -ntp clean verify
Pop-Location
Push-Location frontend
npm ci --no-audit --no-fund
npm run lint && npm run typecheck && npm test && npm run build
npm run coverage && npm run format:check && npm run size-limit
$env:STAGEENSA_E2E_URL='http://127.0.0.1:5189'
$env:STAGEENSA_BROWSER='chrome'
$env:STAGEENSA_MAILPIT_API='http://127.0.0.1:8029'
$env:STAGEENSA_E2E_WRITE='1'
$env:STAGEENSA_CAPTURES='1'
$env:STAGEENSA_CAPTURES_DIR=Join-Path $env:TEMP 'stageensa-rapport'
$env:STAGEENSA_VISUAL_DIR=Join-Path $env:TEMP 'stageensa-visuel'
npm run test:e2e -- --trace off
Pop-Location
```

Utiliser PowerShell 7 pour les enchaînements avec `&&`. La suite Java requiert un schéma séparé terminé par `_test`, dont le contenu est effacé. Les parcours en écriture supposent la démo fraîche et son mot de passe en environnement. Les contrôles du lanceur ont été rejoués trois fois sur chaque version de PowerShell.

```text
17 contrôles réussis sur PowerShell 5.1.26100.10248.
17 contrôles réussis sur PowerShell 7.6.9.
# pass 2
# fail 0
[INFO] Tests run: 103, Failures: 0, Errors: 0, Skipped: 0
[INFO] All coverage checks have been met.
[INFO] All coverage checks have been met.
[INFO] BugInstance size is 0
[INFO] No errors/warnings found
[INFO] BUILD SUCCESS
[INFO] Total time:  03:38 min
Test Files  7 passed (7)
Tests  26 passed (26)
Lines        : 84.5% ( 398/471 )
Size:       127.93 kB gzipped
```

Playwright a terminé avec la sortie suivante.

```text
34 passed (1.6m)
```

## Connexion invalide, persistance et arrêt

Dans le processus de recette uniquement, un secret fictif différent a été fourni à `-Accounts`. Les cinq vérifications ont échoué, aucune valeur de mot de passe n’a été affichée et le lanceur a produit ce message sans réinitialisation.

```text
    !   Le mot de passe commun peut être absent, différent à la création de la base ou modifié pour ce compte.
    !   Si nécessaire, arrêter avec -Stop puis relancer avec -Seed. Attention, -Seed efface les essais de la démo.
```

Après rétablissement de l'environnement de recette, les commandes suivantes ont permis de contrôler les données conservées. Pour ce deuxième démarrage, la configuration synthétique a été délibérément privée de la clé de courriel afin d’exercer le mécanisme local de secours Windows.

```powershell
.\docs\start-stageensa.ps1 -Stop
.\docs\start-stageensa.ps1 -NoSeed -HideAccounts -NoBrowser -ApiPort 8089 -WebPort 5189
.\docs\start-stageensa.ps1 -Accounts
.\docs\start-stageensa.ps1 -Stop
```

Le premier arrêt a libéré les deux processus et arrêté Compose. Les cinq fichiers restants ne contenaient aucune des valeurs de test. Le démarrage sans seed a pris 29,4 s sans afficher de compte. L'annuaire a été régénéré avec les trois inscriptions des parcours Chrome. Il distinguait 75 comptes actifs et deux comptes dont le mot de passe était personnalisé. Les cinq sessions témoins ont été vérifiées de nouveau. Les volumes de travail n'ont pas servi aux essais.

```text
==> Pour commencer · 77 comptes fictifs
==> Coordination (2)
==> Enseignants (9)
==> Responsables d’entreprise (13)
==> Tuteurs (10)
==> Étudiants (43)
Contrôle des secrets · 7 fichiers .run · 2 commandes actives · 0 occurrence(s)
==> Arrêt de StageENSA
    OK  frontend arrêté (PID 1552)
    OK  backend arrêté (PID 23784)
    OK  conteneurs MySQL et Mailpit arrêtés (volumes conservés)
Contrôle des secrets · 6 fichiers .run · 0 commandes actives · 0 occurrence(s)
Comptes = 77, tous conformes au schéma à cinq champs
Ports de recette libérés
```

## Portée de la CI

Une [exécution programmée sur la même révision](https://github.com/amine-LabsCraft/Gestion_Stage_JEE_/actions/runs/50461989525) a échoué au téléchargement de Maven 3.9.16, avant l'analyse Trivy. Les jobs backend, frontend, API et e2e étaient verts. La modification locale prépare Maven en trois tentatives au maximum. Les contrôles suivants conservent leurs conditions d’échec.

`actionlint` termine avec le code 0. Le bloc extrait du workflow a été testé avec Git Bash sur le vrai wrapper et avec une simulation d’indisponibilité. La commande `.\mvnw.cmd -B -ntp dependency:resolve` a réussi en 4,310 s. Aucune nouvelle exécution hébergée n'a été demandée. Le résultat de Trivy sur cette branche reste à vérifier.

```text
Simulation · erreurs 0 · appels 1 · sortie 0
Simulation · erreurs 2 · appels 3 · sortie 0
Simulation · erreurs 3 · appels 3 · sortie 1
```
