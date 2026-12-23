# Démarrer StageENSA dans Claude Code Desktop

> Document de travail : consignes données aux assistants de code pendant le projet. Il ne fait pas partie des livrables. Pour lancer l’application, voir [RUNBOOK.md](RUNBOOK.md) ; pour l’ensemble de la documentation, voir [README.md](README.md).

Dans l’onglet **Code**, crée une session **Local** et sélectionne le dossier `projet_jee`, celui qui contient le PDF et `CLAUDE.md`. Ouvre [les maquettes HTML](ui/maquettes.html) pour voir l’interface proposée. Les instructions permanentes du projet se trouvent à la racine. Les commandes de travail sont déclarées dans `.claude/skills/` et l’agent de revue est dans `.claude/agents/`. Voir la [prise en main Desktop](https://code.claude.com/docs/en/desktop) et le [chargement des skills](https://code.claude.com/docs/en/skills).

La cible est **MySQL 8.4 LTS**. Avant de commencer P02, lire les [preuves du préflight MySQL](validation/README.md). Les commandes de vérification créent une instance de test jetable, soit en Docker, soit avec les binaires Windows installés.

Sur ce poste, un service MySQL **9.4.0** répond à `127.0.0.1:3306`. Les tests SQL ont réussi sur une instance jetable de cette version. Pour le socle sur Windows, utiliser un compte applicatif dédié et une base StageENSA dédiée. Publier le service Compose de développement sur `127.0.0.1:3307` lorsque le service Windows tourne. Conserver une base distincte pour les tests d’intégration.

## Premier prompt à coller

```text
Tu réalises StageENSA dans ce dossier. Lis CLAUDE.md et l’intégralité de Projet_JEE_StageENSA.pdf, puis TASKS.md, ARCHITECTURE.md et docs/TRACABILITE.md. La base de conception existe déjà, avec les diagrammes et la maquette. Vérifie rapidement sa cohérence avec le PDF. Signale les hypothèses à soumettre à l’encadrant et actualise le suivi si tu constates un écart.

Prends ensuite P02. Lis le prompt P02 dans docs/PROMPTS.md et les preuves du préflight dans docs/validation/README.md. Crée le backend Spring Boot 3 sur Java 21 avec Maven Wrapper, la SPA React TypeScript et l’environnement MySQL avec Mailpit. Configure Connector/J, Flyway avec son module MySQL et l’isolation READ COMMITTED. Sur ce poste, le serveur Windows MySQL 9.4.0 utilise 3306. Valide le socle sur une base de test séparée. Le profil reproductible Compose cible MySQL 8.4 LTS et publie 3307 côté hôte. Vérifie ce profil dès que l’image est disponible. Exécute les builds, les migrations et le démarrage du socle. Termine P02 uniquement si ses preuves sont écrites. Si le socle passe, commence P03 par inscription, authentification en session et contrôle des quatre rôles. Utilise des données fictives et ne lis aucun fichier .env externe. Ne simule pas les tests d’intégration.

À la fin, fournis les fichiers modifiés, les commandes réellement exécutées, leurs résultats et les éventuels points bloquants. Les exigences du PDF priment sur la conception lorsque tu constates un écart.
```

## Sessions suivantes

- `/stageensa-tache P04` pour une tâche avec dépendances satisfaites. La même instruction peut être donnée en texte si le sélecteur de skills de Desktop n’affiche pas la commande.
- `/stageensa-recette P04` pour vérifier la tranche et mettre à jour ses preuves. Utiliser l’agent `stageensa-relecteur` pour les changements sensibles de cycle, accès, année ou concurrence. Vérifier dans la session que les fichiers projet sont chargés avant de compter sur leur invocation. [Sous-agents Claude Code](https://code.claude.com/docs/en/sub-agents)
- `/stageensa-ui catalogue étudiant` pour une tranche d’interface. UI/UX Pro Max, Taste Skill, Impeccable et Logo Design Skill sont documentés avec leurs rôles et commandes dans le [guide des skills UI](ui/SKILLS.md).
- Utiliser le mode de planification pour une décision d’architecture ou un diagnostic. Employer le mode d’autorisation usuel en développement. Le fichier `.env.example` décrit les variables de l’application, tandis que les identifiants de démonstration sont propres au profil fictif. Le SMTP de test reste local.
- `/stageensa-recette livraison` pour la recette complète et la préparation de la remise (P10–P11), dans une session où personne d’autre ne modifie le dossier. La [fiche de démonstration](DEMONSTRATION.md) fournit le parcours et les pièces à vérifier.

Les workflows locaux prennent en charge l’implémentation, la recette et l’interface. Java et TypeScript sont lisibles par les outils standards. L’intégration LSP ou navigateur de Claude Code est facultative et utile pour le diagnostic ou la recette. Les migrations, services et tests utilisent les outils de build du projet.
