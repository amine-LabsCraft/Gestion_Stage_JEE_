# Vérification et recette

Les noms de scénarios ci-dessous désignent des tests à implémenter si la preuve liée ne figure pas dans `docs/TRACABILITE.md`. Garder les données fictives, utiliser une horloge fixe et isoler la base d’essais. L’ordre des opérations, la réponse et le contenu persisté font partie de l’assertion. Le [préflight MySQL](docs/validation/README.md) exerce le schéma de vérification avant P02. En P08, reproduire ces courses via le service réel sur deux connexions InnoDB et vérifier la conservation de l’ancien créneau si une replanification échoue.

## Commandes de recette cible

1. Backend depuis `backend/` avec `./mvnw clean verify` ou `./mvnw.cmd clean verify`. JUnit et Mockito pour règles pures, tests Spring et MySQL pour le HTTP, les transactions et les requêtes. Exécuter les tests DB via Testcontainers ou une instance MySQL explicitement réservée aux tests.
   `NotificationMailIT` et `MailDispatcherIT` lisent Mailpit sur `STAGEENSA_MAILPIT_API` (par défaut `http://127.0.0.1:8025`) ; le SMTP de test suit `STAGEENSA_SMTP_HOST` et `STAGEENSA_SMTP_PORT`.
2. Frontend depuis `frontend/` avec `npm ci`, `npm run lint`, `npm run test` et `npm run build`. Vérifier les formulaires, transitions d’interface et états d’erreur avec données fictives.
3. Lance `npm run test:e2e` dans `frontend/` sur la base de démonstration isolée. Le serveur doit utiliser le profil `demo`, le SMTP local Mailpit, des PDF fictifs et le même `STAGEENSA_DEMO_PASSWORD` que Playwright. Edge est utilisé par défaut. Définis `STAGEENSA_BROWSER=chrome` pour Chrome. Si le front est déjà lancé, `STAGEENSA_E2E_URL` indique son URL et désactive le démarrage automatique de Vite. Dans le cas contraire, Vite utilise le port 5173 et son proxy cible `STAGEENSA_API` ou le port 8080 local.
   - Les tests de lecture couvrent la navigation, le clavier, les rôles, les filtres, les listes et la synchronisation des sessions. Le test de reprise des notifications simule une seule coupure côté navigateur. La nouvelle tentative atteint l’API réelle.
   - `STAGEENSA_E2E_WRITE=1` active les écritures, dont les deux inscriptions. Utilise une base de démonstration vierge avec le jeu de données initial. Recrée cette base jetable avant la prochaine exécution complète.
   - `STAGEENSA_CAPTURES=1` produit les captures du rapport. Positionne `STAGEENSA_CAPTURES_DIR` vers un dossier distinct pour examiner les nouveaux fichiers avant de mettre à jour les images de référence.
4. Revérifier l’OpenAPI et rejouer les scénarios de `docs/DEMONSTRATION.md`. Un résultat doit être relié à la version testée. Une commande indisponible reste en attente de preuve.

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
| REC-01 · Interface | Navigation clavier, focus, zoom 200 %, pages à 360, 768 et 1440 px, aucun débordement, erreurs annoncées, alternative structurée aux graphiques. Navigateur, audit a11y et vérification manuelle. |
| REC-02 · Installation et performance | Nouvelle base avec migrations et démo, redémarrage, parcours E2E. Mesurer p95 des listes principales avec 500 étudiants fictifs et 2 000 candidatures. Cible de projet p95 ≤ 500 ms sur environnement local après préchauffage. Rejouable : `docs/validation/rec02-volume.sql` sur `stageensa_demo` fraîche, backend démo sans seed, puis `docs/validation/rec02-mesure.sh` ; relancer le seed ensuite. Relever matériel, requêtes, jeu et résultats. |

En audit, classer les défauts par effet observable. Vérifier que les journaux excluent secrets et pièces, que les autorisations couvrent les exports, que les migrations se font sur une base vide et qu’une restauration de test fonctionne. Attacher des extraits de commandes et des captures contenant des données synthétiques. Pour les valeurs limites temporelles, renseigner instant, fuseau, durée de transaction et comportement exact attendu.

## Socle C0

Voir [recette Windows](docs/lot-0/RECETTE.md). Conserver les violations historiques de backend/src/test/resources/architecture en lecture seule. Un changement de référence est à justifier par un écart supprimé. Seuils de couverture vérifiés à chaque verify. Vitest produit le rapport V8 via npm run coverage.

### Invitation

Les tests de cycle de vie nécessitent STAGEENSA_MAIL_KEY, la base jetable suffixée _test et Mailpit isolé. Consulter [la recette](docs/lot-0/RECETTE.md). Les captures C1 sont pilotées par STAGEENSA_VISUAL_DIR. Mettre les traces Playwright à off pour les parcours contenant des secrets. Ne pas exporter de trace incluant des données de connexion.
