# Vérification et recette

Ce document donne les commandes de test, leurs prérequis et les scénarios de recette. Les preuves d’exécution sont dans la [matrice de traçabilité](docs/TRACABILITE.md), le [journal](TASKS.md#journal-des-preuves) et les [bilans datés](docs/validation/README.md). Les données sont fictives, l’horloge des tests est fixée et la base d’essais est isolée.

## Lancer les tests

| Suite | Commande | Prérequis |
| --- | --- | --- |
| Backend | `cd backend`, puis `./mvnw -B -ntp clean verify` (`.\mvnw.cmd` sous PowerShell) | MySQL et Mailpit démarrés, `STAGEENSA_MAIL_KEY`, application arrêtée, historique Git avec `origin/main` |
| Frontend | `cd frontend`, puis `npm ci`, `npm run lint`, `npm run typecheck`, `npm test` et `npm run build` | Application arrêtée pour `npm ci` |
| Bout en bout | `npm run test:e2e` dans `frontend/` | API en profil `demo` sur une base jetable, `STAGEENSA_DEMO_PASSWORD` |
| Script de lancement | `powershell -ExecutionPolicy Bypass -File scripts\test-start-stageensa.ps1` | Aucun |
| Générateur de `.env` | `node --test scripts/init-env.test.mjs` | Aucun |
| Assistant (optionnel) | `python -m unittest discover -s backend/rag` | Environnement Python de l’assistant et énoncé `Projet_JEE_StageENSA.pdf` à la racine (non versionné) |

La suite backend **vide sa base** : `stageensa_test` par défaut, ou celle que désignent les variables `STAGEENSA_TEST_DB_*`. Ne jamais y mettre une base de travail.

Variables des suites :

- `NotificationMailIT`, `MailDispatcherIT` et les tests d’invitation lisent Mailpit sur `STAGEENSA_MAILPIT_API` (par défaut `http://127.0.0.1:8025`). Le SMTP de test suit `STAGEENSA_SMTP_HOST` et `STAGEENSA_SMTP_PORT`.
- Playwright utilise Edge, ou Chrome avec `STAGEENSA_BROWSER=chrome`. Si l’interface tourne déjà, `STAGEENSA_E2E_URL` donne son adresse. Sinon, Vite démarre sur le port 5173 et relaie vers `STAGEENSA_API` ou le port 8080.
- `STAGEENSA_E2E_WRITE=1` ajoute les parcours d’écriture. Ils modifient la démonstration : relancer le seed ensuite.
- `STAGEENSA_CAPTURES=1` et `STAGEENSA_VISUAL_DIR` produisent les captures.
- Pour les parcours d’invitation, ajouter `-- --trace off` : une trace Playwright contiendrait les liens et les mots de passe.

## Derniers résultats

| Suite | Résultat | Date |
| --- | --- | --- |
| Backend | **115 tests, 0 échec, 0 ignoré**, couverture, format et SpotBugs au vert | 23 décembre 2026 |
| Frontend | **31 tests Vitest**, ESLint, TypeScript et format sans erreur, build réussi | 23 décembre 2026 |
| Script de lancement | **17 contrôles** sous Windows PowerShell 5.1 | 23 décembre 2026 |
| Bout en bout | **74 parcours** sur Chrome, base fictive jetable, sans les parcours de l’assistant | 23 décembre 2026 |
| Assistant, sans réseau | **12 tests Python** | 23 décembre 2026 |
| Assistant, appels réels | 4 parcours navigateur, non relancés depuis | [12 décembre 2026](docs/validation/VERIFICATION-PASSAGE.md) |

## Scénarios prioritaires

| Scénario | Assertions et niveau |
| --- | --- |
| ACC-01 · Identité et unicité | BCrypt, email normalisé, rôle singleton, matricule unique, société en attente authentifiée mais sans publication. DB et API. |
| ACC-02 · Autorisation contextualisée | Matrice des quatre rôles. Session expirée, désactivation déjà connectée, CSRF actif, accès limité aux dossiers, fichiers, exports et jury assignés. API défensive. |
| OFF-01 · Modération et catalogue | Une décision par filière, correction d’un refus motivé, édition restreinte après publication, filtres et tri stables, visibilité et clôture autour du minuit local. Service, DB et navigateur. |
| OFF-02 · Dates et durées | Bornes inclusives des trois types, candidature interdite après délai, égalités de dates et nombre de places invalide. Unitaire et API. |
| CAN-01 · Cycle candidature | Filière/PFE, unicité après retrait, plafond actif, transition illégale, date de l’entretien, motif et notification. DB et API. |
| CAN-02 · Plafond et confirmation | Avec deux connexions et synchronisation, confirmer deux offres ou accepter deux candidats pour la dernière place. Vérifier exactement un résultat autorisé, annulation des autres, libération de places, unicité convention, rollback en cas d’échec et réessai. DB et API. |
| CON-01 · Validation et PDF | Champs obligatoires, gratification conditionnelle, statut, numéro unique en concurrence, texte Unicode, provenance du PDF persistant et reprise d’un échec de génération. DB, extraction PDF, contrôle visuel. |
| CON-02 · Signature et avenant | Signature subordonnée au tuteur et à l’encadrant, stage bloqué sans signature, rappel à J−7 idempotent, convention figée et version d’avenant. DB et API. |
| SUI-01 · Charge et rapports | Neuvième étudiant refusé à la valeur initiale, course d’affectation, dépôt aux deux bornes, alerte périodique, commentaires horodatés sans suppression. DB et API. |
| SUI-02 · Tutorats et fichiers | Accès tuteur limité au stage, évaluation après fin et unique, critères obligatoires et notes 0–20, faux PDF rejeté, taille finale paramétrable au défaut de 20 Mo. DB et API. |
| SOU-01 · Planning | PFE uniquement, après fin et rapport final, trois enseignants distincts avec encadrant. Salle ou juré en conflit, conflits concurrents avec débuts différents et créneaux adjacents autorisés. DB et navigateur. |
| SOU-02 · Note et PV | Notes 0 et 20, moyenne pondérée à trois jurés et tuteur, seuils et cas à la limite, non-PFE évalué par le tuteur, aucun PV validé avec une note manquante. Après verrouillage, correction via demande et nouvelle version. Unitaire, DB, PDF et API. |
| TRA-01 · Notifications et historique | Même événement en interne et par SMTP, échec puis reprise, déduplication d’un job relancé, présence de qui/quand/motif, isolation des destinataires. DB et Mailpit. |
| TRA-02 · Pilotage et année | Placement par étudiants distincts sur la filière, dénominateur zéro, secteurs, villes, charge, CSV cohérent et formule neutralisée. Année archivée lisible, mutations et jobs concurrents refusés. DB, API et navigateur. |
| DIAG-01 · Régressions D01–D12 | `MailDispatcherIT` (réservation, bail, reprises bornées, Mailpit), `DiagnosticRegressionIT` (D03, D06, D07, D08, D10, D11), `DossierCoherenceIT` (D02, D04, D05), `MinutesRectificationIT` (D09), `ArchivedAccountIT` (D12), `ListFiltersIT` (filtres serveur). MySQL, horloge contrôlée. Bilan : `docs/validation/RECETTE-2026-12-12.md`. |
| INV-01 · Invitation et mot de passe | Lien valable 72 h (invitation) ou 1 h (oubli), utilisable une seule fois, double consommation concurrente refusée, renvoi limité au périmètre, réponse identique pour une adresse inconnue, autres sessions fermées après changement. `PasswordLifecycleIT`, `PasswordPolicyTest`, `TokenServiceTest`, `MailKeyTest`, `Passwords.test.tsx`. DB, Mailpit et navigateur. |
| DEM-01 · Comptes de démonstration | Annuaire exporté sur une base `_demo` seulement, domaine fictif seulement, mot de passe affiché uniquement si la connexion réussit. `DemoAccountsExporterIT`, `scripts/test-start-stageensa.ps1`. |
| REC-01 · Interface | Navigation clavier, focus, zoom 200 %, pages à 360, 768 et 1440 px, aucun débordement, erreurs annoncées, alternative structurée aux graphiques. Navigateur, audit a11y et vérification manuelle. |
| REC-02 · Installation et performance | Nouvelle base avec migrations et démo, redémarrage, parcours E2E. Mesurer p95 des listes principales avec 500 étudiants fictifs et 2 000 candidatures. Cible de projet p95 ≤ 500 ms sur environnement local après préchauffage. Rejouable : `docs/validation/rec02-volume.sql` sur `stageensa_demo` fraîche, backend démo sans seed, puis `docs/validation/rec02-mesure.sh` ; relancer le seed ensuite. Relever matériel, requêtes, jeu et résultats. |

En audit, classer les défauts par effet observable. Vérifier que les journaux excluent secrets et pièces, que les autorisations couvrent les exports, que les migrations se font sur une base vide et qu’une restauration de test fonctionne. Attacher des extraits de commandes et des captures contenant des données synthétiques. Pour les valeurs limites temporelles, renseigner instant, fuseau, durée de transaction et comportement exact attendu.

## Contrôles de qualité

- `clean verify` échoue si une règle d’architecture est enfreinte, si la couverture baisse sous les seuils, si un fichier modifié est mal formaté ou si SpotBugs trouve un défaut.
- Les écarts d’architecture historiques sont listés dans `backend/src/test/resources/architecture`. Ne modifier cette référence que pour retirer un écart supprimé.
- `npm run coverage` produit le rapport de couverture du frontend.
- Les commandes complètes sous Windows, avec leurs résultats et leurs limites, sont dans la [recette du lot 0](docs/lot-0/RECETTE.md).
