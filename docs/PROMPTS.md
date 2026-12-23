# Missions Claude Code

> Document de travail : consignes données aux assistants de code pendant le projet. Il ne fait pas partie des livrables. Pour lancer l’application, voir [RUNBOOK.md](RUNBOOK.md) ; pour l’ensemble de la documentation, voir [README.md](README.md).

## P01 — Conception et traçabilité

> Lis les dix pages de `Projet_JEE_StageENSA.pdf`, `CLAUDE.md` et `ARCHITECTURE.md`. Crée neuf sources PlantUML dans `docs/uml/` pour D1, D2, D3-S1 à S3, D4 et D5-offre, D5-candidature et D5-convention. Ajoute D6 relationnel et D7 composants comme compléments. D2 doit avoir des attributs typés, multiplicités et méthodes métier représentatives. D3 matérialise transactions, branches d’échec et notifications. D5 montre chaque transition, acteur, garde et effet. Crée `docs/TRACABILITE.md` avec une ligne pour chacune des 36 fonctionnalités et des 48 règles, pages, conception, preuve attendue et état. Reste dans `docs/uml/` et `docs/TRACABILITE.md`. Utilise `FAIT` uniquement pour une pièce présente, `À vérifier` pour un test non exécuté. N’utilise ni secret ni donnée réelle. Rends les chemins, la couverture vérifiée et les écarts.

## P02 — Fondations exécutables

> Prends P02 et P03 dans `TASKS.md`. Crée le socle reproductible Java 21 / Spring Boot 3.5 / Maven Wrapper, les migrations et le service Compose MySQL 8.4 LTS, Mailpit et la SPA React/TypeScript. Utilise InnoDB, Connector/J, `flyway-mysql` et `READ COMMITTED`. Lis le préflight MySQL et reprends les contraintes et l’ordre des verrous définis dans `DATABASE.md`. Conserve une base de test séparée. Écris le contrat session/CSRF et une première tranche inscription → validation → connexion avec service et tests. Relie les écrans à de véritables endpoints. Garde les permissions usuelles, le modèle de scopes RG6 et les décisions d’architecture. Avant de clore, montre la compilation, les résultats de tests et un lancement depuis une base vide. Si un outil bloque, indique l’erreur exacte et poursuis sur les travaux indépendants.

## P04 à P09 — Livraison incrémentale

> Exécute la prochaine tâche dont les dépendances sont satisfaites dans `TASKS.md`. Lis les références PDF associées, le diagramme, `DATABASE.md`, `API.md`, `TESTING.md` et `DESIGN.md`. Commence par les invariants positifs et négatifs, implémente la transaction et le parcours UI, puis exécute les tests ciblés et le build. Pour une collision ou une course, utilise deux transactions MySQL indépendantes. Actualise `docs/TRACABILITE.md` avec le nom du test exécuté et son résultat. N’incrémente aucun statut sur la base d’un résultat supposé.

## P10 et P11 — Recette complète et remise

La mission complète est dans le skill [`stageensa-recette`](../.claude/skills/stageensa-recette/SKILL.md) : tests de toutes les parties, corrections, livrables et verdict de remise. Elle remplace l’ancien prompt de cette section.

Dans une nouvelle session Claude Code ouverte sur `projet_jee`, quand aucune autre session n’y travaille :

```text
/stageensa-recette livraison
```

Si le sélecteur ne propose pas la commande :

```text
Lis .claude/skills/stageensa-recette/SKILL.md et exécute la mission complète, portée « livraison », de l’étape 0 à l’étape 7. Ne t’arrête que pour les cas listés dans « S’arrêter et demander ».
```

## P11 — README illustré

Mission à lancer quand aucune autre session ne modifie le dossier, de préférence après `/stageensa-recette livraison` pour disposer des chiffres définitifs :

```text
Lis docs/PROMPTS.md, section « P11 — README illustré », et exécute la mission en entier.
```

### Mission

Réécris `README.md` à la racine, en français. Une personne qui ne connaît pas le projet doit comprendre ce qu’il fait, le voir en images, l’installer et l’essayer sans autre document. C’est une pièce du livrable 1 : le PDF exige les instructions d’installation et d’exécution.

Pars du README actuel. Il contient déjà seize sections, des captures et des diagrammes Mermaid. Garde ce qui est juste, corrige ce qui a vieilli, complète ce qui manque. Ne supprime aucune information exacte sans l’avoir déplacée dans un document existant et liée.

### 1. Vérifier avant d’écrire

1. Lis `CLAUDE.md`, `Projet_JEE_StageENSA.pdf`, `ARCHITECTURE.md`, `DATABASE.md`, `API.md`, `TESTING.md`, `DESIGN.md`, `docs/README.md`, `docs/RUNBOOK.md`, `docs/DEMONSTRATION.md`, `docs/TRACABILITE.md` et `docs/uml/README.md`.
2. Relève chaque fait dans le code : versions dans `backend/pom.xml` et `frontend/package.json`, tables dans les migrations V1 à la dernière, statuts et transitions dans les énumérations Java, routes et écrans dans `frontend/src/App.tsx`, variables dans `.env.example`, tâches planifiées dans `ScheduledJobs.java`.
3. Les nombres de tests viennent de `TESTING.md` ou d’une exécution de cette session. Un chiffre introuvable ne s’écrit pas.
4. Ne lis ni `.env` ni `compte.txt`. Aucun mot de passe, jeton ou donnée réelle dans le README ou les images.

### 2. Plan attendu

| Partie | Contenu | Image ou diagramme |
| --- | --- | --- |
| En-tête | Nom, phrase de présentation, badges exacts, binôme, encadrant, année, liens rapides | Logo actuel `frontend/public/stageensa-horizontal.svg`, logos ENSA et université |
| Démarrage rapide | Trois commandes, résultat attendu, adresses, arrêt | Capture de la connexion |
| Le projet en une minute | Problème, réponse, ce qui change pour chaque profil | Schéma avant / après en Mermaid |
| Fonctionnalités | Les sept modules et les 36 fonctionnalités F, une ligne utile chacune, état réel | — |
| Visite guidée | Étudiant, entreprise et tuteur, enseignant, coordinateur, mobile : ce qu’on voit, ce qu’on peut y faire | Les 16 captures de `docs/rapport/captures/` |
| Parcours complet d’un PFE | De l’offre au procès-verbal, avec les acteurs et les décisions | Mermaid, puis D4 (vues 1 et 2) |
| Cycles de vie | Offre, candidature, convention, soutenance : transitions, acteur, condition | Mermaid conforme au code, liens vers D5 |
| Règles de gestion | Les règles qui surprennent, expliquées par un exemple, puis lien vers les 48 RG | D3-S1, D3-S2 et D3-S3 commentés |
| Documents produits | Convention, avenant, procès-verbal, exports CSV, courriels | Première page de la convention et du PV en PNG |
| Architecture | Couches, packages, choix techniques et leur raison, trajet d’une requête | Mermaid et D7 |
| Modèle de données | Tables par domaine, contraintes qui protègent les règles | ER Mermaid réduit, D2 (vue 0) et D6 (vues 1 à 6) |
| Sécurité | Session, CSRF, rôles, isolement par filière, entreprise et affectation, fichiers | Mermaid de séquence |
| Installation | Prérequis, configuration, lancement automatique et manuel, variables, dépannage des cinq erreurs les plus probables | Mermaid des services et des ports |
| Démonstration | Comptes fictifs sans mot de passe, six moments à jouer | — |
| API | Swagger, exemple d’appel complet avec CSRF, format des erreurs | — |
| Tests et qualité | Suites, commandes, derniers résultats datés, CI | Pyramide ou schéma en Mermaid |
| Organisation du dépôt | Arborescence commentée, où trouver quoi | Arbre en texte |
| Limites et perspectives | Points ouverts F1.5, D09 et D11, améliorations prévues | — |
| Livrables, auteurs, usage de l’IA | Correspondance avec la page 10 du PDF, binôme, encadrant, assistants utilisés | — |

### 3. Images

- Regarde chaque image avant de l’utiliser. Elle doit montrer l’interface actuelle, sans donnée réelle ni mot de passe.
- Si une capture est périmée, régénère-la sur une démonstration jetable avec `.claude/skills/stageensa-recette/environnement.sh`, puis la suite `captures`. Ne prends jamais de capture sur la base de travail.
- Convertis avec PyMuPDF la première page de `docs/rapport/exemples/convention-exemple.pdf` et de `docs/rapport/exemples/pv-exemple.pdf` en PNG lisibles, dans ce même dossier, sous 300 ko chacun.
- Pas de maquette présentée comme une capture, ni d’image générée ou prise sur Internet, hors badges.
- Chaque image a un texte alternatif précis et une légende qui dit ce qu’il faut y remarquer. Bureau : pleine largeur ou deux par ligne. Mobile : 260 px de large.

### 4. Diagrammes

- Mermaid pour expliquer simplement dans la page, SVG de `docs/uml/rendered/` pour le détail de conception. Ne montre pas deux fois la même chose.
- Quinze nœuds au plus par diagramme Mermaid, libellés en français, lisible en thème clair et sombre, sans couleur porteuse de sens à elle seule.
- D2, D4 et D6 entiers sont illisibles en petit : affiche leurs vues, avec un lien vers la version complète.
- Chaque statut, table et flèche existe dans le code. En cas d’écart avec un `.puml`, le code et le PDF tranchent : signale l’écart.
- Chaque diagramme est suivi d’une ou deux phrases qui disent quoi en retenir.

### 5. Écriture

- Phrases courtes, mots simples, un terme technique expliqué à sa première apparition. Pas de superlatif ni de promesse non vérifiée.
- Sommaire cliquable. Les longs détails vont dans des blocs `<details>`, jamais les étapes d’installation.
- Commandes en blocs `powershell` ou `bash`, testées telles quelles.
- Liens relatifs vers le dépôt, avec `/` et les majuscules exactes : GitHub y est sensible, Windows non.

### 6. Contrôler puis conclure

1. Vérifie par script que chaque lien, image et ancre existe, casse comprise, et que chaque image est suivie ou prête à être suivie par Git, donc non ignorée.
2. Rends tous les diagrammes Mermaid avec `@mermaid-js/mermaid-cli`, installé dans un dossier temporaire hors du dépôt : aucune erreur de syntaxe.
3. Affiche le README en HTML dans le navigateur, à 1 280 et 390 px, et regarde-le du début à la fin.
4. Suis les étapes d’installation depuis une copie propre du projet, sur les ports de l’environnement jetable.
5. Cherche les secrets avec `gitleaks dir --redact --no-banner README.md docs`.
6. Mets à jour `docs/README.md` si une section a changé de nom. Ne crée aucun autre markdown, ne fais ni commit ni push sans accord.

Réponds avec les sections ajoutées ou corrigées, les images régénérées, le résultat de chaque contrôle et les faits que tu n’as pas pu vérifier.
