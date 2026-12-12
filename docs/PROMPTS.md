# Missions Claude Code

> Document de travail : consignes données aux assistants de code pendant le projet. Il ne fait pas partie des livrables. Pour lancer l’application, voir [RUNBOOK.md](RUNBOOK.md) ; pour l’ensemble de la documentation, voir [README.md](README.md).

## P01 — Conception et traçabilité

> Lis les dix pages de `Projet_JEE_StageENSA.pdf`, `CLAUDE.md` et `ARCHITECTURE.md`. Crée neuf sources PlantUML dans `docs/uml/` pour D1, D2, D3-S1 à S3, D4 et D5-offre, D5-candidature et D5-convention. Ajoute D6 relationnel et D7 composants comme compléments. D2 doit avoir des attributs typés, multiplicités et méthodes métier représentatives. D3 matérialise transactions, branches d’échec et notifications. D5 montre chaque transition, acteur, garde et effet. Crée `docs/TRACABILITE.md` avec une ligne pour chacune des 36 fonctionnalités et des 48 règles, pages, conception, preuve attendue et état. Reste dans `docs/uml/` et `docs/TRACABILITE.md`. Utilise `FAIT` uniquement pour une pièce présente, `À vérifier` pour un test non exécuté. N’utilise ni secret ni donnée réelle. Rends les chemins, la couverture vérifiée et les écarts.

## P02 — Fondations exécutables

> Prends P02 et P03 dans `TASKS.md`. Crée le socle reproductible Java 21 / Spring Boot 3.5 / Maven Wrapper, les migrations et le service Compose MySQL 8.4 LTS, Mailpit et la SPA React/TypeScript. Utilise InnoDB, Connector/J, `flyway-mysql` et `READ COMMITTED`. Lis le préflight MySQL et reprends les contraintes et l’ordre des verrous définis dans `DATABASE.md`. Conserve une base de test séparée. Écris le contrat session/CSRF et une première tranche inscription → validation → connexion avec service et tests. Relie les écrans à de véritables endpoints. Garde les permissions usuelles, le modèle de scopes RG6 et les décisions d’architecture. Avant de clore, montre la compilation, les résultats de tests et un lancement depuis une base vide. Si un outil bloque, indique l’erreur exacte et poursuis sur les travaux indépendants.

## P04 à P09 — Livraison incrémentale

> Exécute la prochaine tâche dont les dépendances sont satisfaites dans `TASKS.md`. Lis les références PDF associées, le diagramme, `DATABASE.md`, `API.md`, `TESTING.md` et `DESIGN.md`. Commence par les invariants positifs et négatifs, implémente la transaction et le parcours UI, puis exécute les tests ciblés et le build. Pour une collision ou une course, utilise deux transactions MySQL indépendantes. Actualise `docs/TRACABILITE.md` avec le nom du test exécuté et son résultat. N’incrémente aucun statut sur la base d’un résultat supposé.

## P10 et P11 — Revue et soutenance

> Gèle les changements de périmètre, fais relire RG et D en lecture seule, puis exécute `TESTING.md` et le scénario de démonstration. Vérifie les sept modules, quatre profils, données minimales, CSV, PDF, SMTP local et archivage. Compile depuis une base et un cache de build propres si disponibles. Vérifie le rapport de sept chapitres et ajoute uniquement des captures et résultats issus de l’application. Présente les défauts par gravité, leurs preuves et leur impact, puis rejoue les tests après correction.
