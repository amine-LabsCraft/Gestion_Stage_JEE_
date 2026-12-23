---
name: stageensa-recette
description: Tester StageENSA de bout en bout, corriger les défauts trouvés et préparer la remise, ou vérifier une seule tranche, à partir de la matrice F/RG et de résultats réellement exécutés.
disable-model-invocation: true
argument-hint: "livraison | ID tâche (P04) | module"
---

# Recette StageENSA

Portée demandée : `$ARGUMENTS`.

- `livraison` ou portée vide : exécute toute la mission ci-dessous, de l’étape 0 à l’étape 7.
- Une tâche (`P04`) ou un module (`soutenances`) : étapes 0 et 1, puis les seuls tests de la portée, la suite du module touché et l’étape 6 pour ces lignes.

## Mission

Remise imminente. Teste toutes les parties du projet, corrige les défauts, rejoue jusqu’à ce que tout passe, puis rends un verdict de remise. Avance sans attendre de validation intermédiaire, sauf pour les cas listés dans « S’arrêter et demander ».

La mission est finie quand chaque ligne du tableau de l’étape 7 a un résultat obtenu pendant cette session, sur la version finale du code.

### Ce que « tout passe » veut dire

- 0 échec et 0 erreur dans chaque suite. Tout test ignoré est nommé, avec sa raison.
- Un test rouge se corrige dans le code fautif. Interdits : supprimer, ignorer ou affaiblir un test, baisser un seuil de couverture, ajouter une exception d’architecture, SpotBugs, axe ou ESLint, allonger un délai pour masquer une course.
- Un test ne change que s’il contredit le PDF ou un choix d’interface déjà documenté. Cite alors la référence.
- Un test instable est un défaut : trouve la cause, puis fais-le passer trois fois de suite.
- Lis le code de sortie de l’outil lui-même, jamais celui d’un `grep` ou d’un `tail` placé après. Pour Maven, exige aussi `BUILD SUCCESS` : les tests peuvent passer et Spotless ou SpotBugs échouer ensuite.
- Un contrôle non lancé est écrit « non lancé », avec la raison. Jamais « réussi ».

### S’arrêter et demander

Commit, push, pull request, envoi réel, déploiement, téléchargement d’un outil ou d’une image Docker absente, action sur une base ou un conteneur de travail, migration déjà appliquée à modifier, suppression d’un fichier que tu n’as pas créé, changement d’une règle imposée. F1.5, D09 et D11 appartiennent à l’encadrant : n’y réponds pas à sa place. Pendant l’attente, continue le reste.

## 0. Vérifier que la voie est libre

1. Lis `CLAUDE.md`, `ARCHITECTURE.md`, `TASKS.md`, `docs/TRACABILITE.md`, `TESTING.md` et les dix pages de `Projet_JEE_StageENSA.pdf`. Le PDF prévaut.
2. Vérifie qu’aucune autre session ne modifie ce dossier : liste les sessions si tu as l’outil, et compare deux fois, à une minute d’écart, `git status --short` et les dates des derniers fichiers modifiés. Si quelqu’un écrit, arrête-toi et dis-le.
3. L’arbre contient beaucoup de travail non validé dans Git. Il est voulu. N’utilise jamais `git stash`, `git reset`, `git checkout --`, `git restore` ni `git clean`.
4. Avant toute correction, garde une sauvegarde hors du dépôt : `git diff --binary HEAD` et une archive des fichiers non suivis, dans `/tmp/stageensa-recette/preuves/`. Exclus `compte.txt`.
5. Ne lis ni `.env`, ni `compte.txt`, ni `.run/comptes-demo.json`. N’affiche aucun mot de passe, y compris ceux de l’environnement jetable.

## 1. Préparer l’environnement jetable

Utilise l’outil **Bash** (Git Bash). PowerShell 7 n’est pas installé : les anciens blocs PowerShell de `docs/lot-0/RECETTE.md` ne marchent pas sous PowerShell 5.1.

```bash
S=.claude/skills/stageensa-recette/environnement.sh
bash $S preparer        # copie du projet, MySQL 8.4 sur 3407, Mailpit sur 8035
source /tmp/stageensa-recette/env.sh
```

| Commande | Effet |
| --- | --- |
| `bash $S synchroniser` | Recopie l’arbre de travail dans la copie. **À lancer après chaque correction**, jamais pendant qu’une suite tourne. |
| `bash $S demo N` | Démonstration N (1 à 3) : base neuve avec jeu fictif, API `8195+N`, interface compilée `5295+N`, Mailpit `8035+N`. Environ une minute. Demande le jar et `npm run build`. |
| `bash $S arreter N` | Arrête la démonstration N. |
| `bash $S nettoyer` | Retire uniquement ce que le script a créé. Journaux et preuves restent dans `/tmp/stageensa-recette/`. |

Les tests tournent dans `/tmp/stageensa-recette/copie`, les corrections se font dans le dépôt. L’application de travail (8080, 5173), ses bases et les autres conteneurs ne sont jamais touchés. La copie est en fins de ligne LF, comme la CI : dans le dépôt, qui mélange LF et CRLF sous Windows, Spotless peut échouer à tort. L’état du shell ne persiste pas : refais `source` dans chaque commande.

Pour aller vite sans fausser les résultats, lance ensemble les contrôles indépendants, en arrière-plan pour les plus longs, avec un journal par contrôle dans `/tmp/stageensa-recette/journaux/`. Pas plus de trois démonstrations, et aucune mesure de performance pendant une autre suite.

## 2. Tests automatiques

**Lot A, en parallèle, depuis la copie :**

| Partie | Commande |
| --- | --- |
| Backend, MySQL, concurrence, sécurité, PDF, architecture, couverture, Spotless, SpotBugs | `cd backend && bash mvnw -B -ntp clean verify` |
| Frontend | `npm ci`, puis en parallèle `npm run lint`, `npm run typecheck`, `npm run format:check`, `npm run coverage` (contient les tests Vitest), `npm run knip`, puis `npm run build` et `npm run size-limit` |
| Dépendances | `npm audit --registry=https://registry.npmjs.org --audit-level=high` |
| Lanceur et outils | `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-start-stageensa.ps1`, `node --test scripts/init-env.test.mjs`, `python -m unittest discover -s backend/rag`, `actionlint` |
| Secrets | `gitleaks git --redact --no-banner --log-opts="origin/main..HEAD" .` et `gitleaks dir --redact --no-banner` sur `docs`, `backend/src`, `frontend/src`, `frontend/e2e`, `scripts` et `.claude` |

**Lot B, après le jar et `npm run build` :** démarre les démonstrations 1, 2 et 3, puis dans `frontend/`, chaque commande après `source /tmp/stageensa-recette/demo-N.sh` :

| Démonstration | Commande |
| --- | --- |
| 1 | `npx playwright test parcours identite` |
| 2 | `STAGEENSA_VISUAL_DIR=/tmp/stageensa-recette/preuves/visuel npx playwright test decisions assistant lot0-visuel` |
| 3 | `STAGEENSA_E2E_WRITE=1 npx playwright test ecritures` |
| 2, remise à neuf ensuite | `STAGEENSA_CAPTURES=1 STAGEENSA_CAPTURES_DIR=/tmp/stageensa-recette/preuves/captures npx playwright test captures` |

Compare le total à `npx playwright test --list` : aucun fichier oublié. Ajoute `--output` avec un dossier propre à chaque lancement parallèle. Les écritures modifient leur base : `demo 3` avant de les rejouer.

**Contrat d’API :** compare chemins et schémas de `http://127.0.0.1:8196/api/v1/openapi` avec `docs/api/openapi.json`, régénère ce fichier en cas d’écart, puis lance Spectral, `scripts/contrat.mjs` et `oasdiff breaking … --fail-on WARN` contre `origin/main`, comme dans `.github/workflows/ci.yml`.

Les réponses de l’assistant demandent une clé et `STAGEENSA_E2E_RAG=1` : sans elles, écris « non lancé ».

**Performance, seule, à la fin :** REC-02, cible p95 ≤ 500 ms, sur la démonstration 1 remise à neuf. Le chemin `/api/v1` fait partie de l’adresse attendue par le script.

```bash
docker exec -i stageensa-recette-db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 recette_1_demo' < docs/validation/rec02-volume.sql
source /tmp/stageensa-recette/demo-1.sh
STAGEENSA_API=http://127.0.0.1:8196/api/v1 bash docs/validation/rec02-mesure.sh
```

## 3. Exigences et parcours

1. **F et RG.** Pour les 36 fonctionnalités et les 48 règles, retrouve dans le code le contrôle, le test qui l’exerce et son résultat dans les journaux de cette session. Une règle sans test négatif reçoit un test. Priorité : RG6, RG15, RG17, RG18, RG21 à RG24, RG30, RG37 à RG43, RG48.
2. **Quatre profils plus le tuteur.** Rejoue les six moments de `docs/DEMONSTRATION.md` dans le navigateur, à 1 440 et 375 px : aucune erreur console, aucun 5xx, aucun bouton sans effet, messages d’erreur compréhensibles.
3. **Accès croisés.** Avec une session de chaque rôle, appelle par identifiant les ressources d’une autre filière, entreprise ou affectation : listes, détails, PDF, CSV, jury, tableau de bord. Attendu : 403 ou 404, sans fuite. CSRF absent refusé, année archivée en lecture seule.
4. **Pièces générées.** Ouvre et regarde chaque page d’une convention, d’un avenant et d’un PV : accents, logos, numéro, montants, signatures, pagination. Vérifie le CSV et les courriels dans Mailpit.
5. **Tâches planifiées.** Clôture, expiration, rappels : deux exécutions ne produisent qu’un effet.
6. **Volumes du PDF.** En SQL : au moins 30 étudiants, 10 entreprises, 25 offres, 60 candidatures.
7. **Relecture indépendante.** Demande à l’agent `stageensa-relecteur` d’examiner l’isolement, la concurrence, les notes et l’archivage. Vérifie toi-même chaque écart avant de corriger.

## 4. Corriger

Un défaut à la fois : reproduire, écrire le test qui échoue quand il manque, corriger la cause au bon niveau (service, transaction ou base), `synchroniser`, test ciblé, puis suite du module. Ordre : perte de données ou accès indu, règle imposée, parcours bloqué, affichage. Pas de refonte ni d’ajout de fonctionnalité.

Constat du 23 décembre 2026, à revérifier en premier :

- `parcours.spec.ts`, profil entreprise, échoue sur `/entreprise/offres` à 1 440 px. axe signale `link-in-text-block` : les liens de la colonne « Candidatures » ne se distinguent du texte que par la couleur.

Après la dernière correction, `synchroniser`, puis relance **en entier** les lots A et B. Seul ce dernier passage compte.

## 5. Livrables du PDF, page 10

- **Livrable 1.** Sources, jeu de démonstration, README. Suis le README à la lettre depuis la copie propre et corrige toute instruction fausse. Les ports de travail sont occupés : utilise ceux de l’environnement jetable.
- **Livrable 2.** Rapport avec les sept parties imposées, D1 à D5 commentés et le tableau des RG. Les chiffres du rapport, de `TESTING.md` et de `docs/TRACABILITE.md` sont ceux de cette session. Vérifie que `StageENSA-Rapport-JEE.pdf` est plus récent que ses sources. Aucun compilateur LaTeX n’était installé le 23 décembre : si c’est encore le cas, demande l’accord pour Tectonic ou donne la marche à suivre sur Overleaf. Après compilation, regarde chaque page.
- **Diagrammes.** Les SVG correspondent aux `.puml`, et les `.puml` au code (statuts, transitions, tables, dont V4).
- **À ne pas remettre.** `compte.txt` contient des mots de passe et n’est pas ignoré par Git : signale-le, sans le supprimer. Liste aussi les notes de travail, `.env`, `.run/`, `node_modules` et `target`.
- Liens relatifs des markdown valides, noms du binôme et de l’encadrant cohérents.

## 6. Écrire les preuves dans les fichiers existants

Ne crée aucun nouveau markdown. Remplace ce qui est périmé :

| Fichier | À mettre à jour |
| --- | --- |
| `TESTING.md` | « Derniers résultats » : nombres et date de cette session |
| `docs/TRACABILITE.md` | Statut et preuve de chaque F et RG, nom du test exécuté |
| `TASKS.md` | Une ligne datée au journal des preuves, états P10 et P11 |
| `CHANGELOG.md` | Défauts corrigés |
| `docs/DEMONSTRATION.md`, `README.md`, `docs/RUNBOOK.md` | Seulement ce qui s’est révélé faux |
| `docs/RAPPORT.md` et `docs/rapport-latex/` | Chiffres du chapitre des tests, puis tableaux générés |

Termine par `bash $S nettoyer` et vérifie que l’application de travail répond toujours.

## 7. Réponse finale

Commence par une phrase : **prêt à remettre**, **prêt avec réserves** ou **pas prêt**. Puis :

1. Tableau : partie, commande, résultat (nombre de tests, échecs, ignorés), durée. Une ligne par contrôle des étapes 2, 3 et 5, y compris « non lancé ».
2. Défauts corrigés : effet pour l’utilisateur, référence F ou RG, fichier, test ajouté.
3. Ce qui reste ouvert, par gravité, dont les questions à l’encadrant. Semgrep, Trivy, ZAP et Lighthouse tournent dans la CI GitHub : indique s’ils ont été exécutés sur cette version.
4. Les gestes qu’il me reste à faire avant la remise, dans l’ordre. Propose le commit, ne le fais pas sans accord.
