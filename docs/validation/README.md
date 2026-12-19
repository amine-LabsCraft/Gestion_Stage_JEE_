# Preuves de préparation et de validation

## Index des preuves

| Document | Contenu |
| --- | --- |
| [RECETTE-2026-12-12.md](RECETTE-2026-12-12.md) | Recette de finalisation : D01 à D12 avant et après, campagne de tests, démonstration lancée avec le jar réel, volumes SQL |
| [VERIFICATION-PASSAGE.md](VERIFICATION-PASSAGE.md) | Campagne intégrant l’assistant Passage, mesures de charge, captures de l’assistant ([assistant/](assistant)) |
| [Recette du lot 0](../lot-0/RECETTE.md) | Contrôles de qualité, invitations et mots de passe, après la recette du 12 décembre |
| [DIAGNOSTIC-BACKEND.md](DIAGNOSTIC-BACKEND.md) et [PassageDiagnosticIT.java](PassageDiagnosticIT.java) | Diagnostic du backend : les douze scénarios d’observation |
| [QUESTIONS-ENCADRANT.md](QUESTIONS-ENCADRANT.md) | F1.5, D09 et D11 à trancher par l’encadrant |
| [captures-2026-12-12/](captures-2026-12-12) | 15 captures Playwright de la recette finale |
| [rec02-volume.sql](rec02-volume.sql), [rec02-mesure.sh](rec02-mesure.sh) | Volume et mesure de performance (REC-02) |
| [mysql-preflight.sql](mysql-preflight.sql), [mysql_preflight.py](mysql_preflight.py) | Préflight MySQL 8.4 et 9.4 (préparation) |

## Recette de finalisation du 12 décembre 2026

Le [bilan de recette](RECETTE-2026-12-12.md) donne, pour D01 à D12, les valeurs avant et après, les fichiers et les tests de régression. Il contient aussi la campagne de tests, la démonstration réalisée avec le jar réel, les volumes SQL, les PDF, Mailpit et les [captures](captures-2026-12-12/).

## Revue du 12 décembre 2026

Le [diagnostic du backend](DIAGNOSTIC-BACKEND.md) réunit les observations de douze scénarios supplémentaires sur MySQL. Le [prompt pour Claude Code Desktop](../ui/REFONTE-CLAUDE.md) indique les priorités, les cas à corriger et les tests à intégrer dans la suite standard.

## Préparation du 9 décembre 2026

## Énoncé et conception

Lecture intégrale des dix pages. Contrôle de 36 identifiants F et 48 identifiants RG dans la [matrice](../TRACABILITE.md), à comparer aux références du PDF. Les onze sources PlantUML ont été rendues avec PlantUML 1.2025.10 et Graphviz 2.44.1 et examinées sur la planche de contrôle. Les neuf diagrammes demandés D1–D5 ont un SVG. Les deux compléments D6–D7 traitent le modèle relationnel et les composants. La validation académique des interprétations reste à obtenir.

## Interface

- **UI/UX Pro Max.** Recherche de système visuel pour un outil interne universitaire et recherche ciblée sur le filtrage, les états vides, le clavier et les tableaux. Les recommandations retenues portent sur la clarté des actions et l’accès mobile. [Révision consultée](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill/tree/7a2be2524d438f1b9518172cdefcafde63d8ef9a)
- **Taste Skill.** Vérification du texte sans signalement et rendu Chrome à 390, 768, 1024 et 1440 px. Après correction du contraste et rapprochement de l’action catalogue, aucun défaut de contraste, débordement, cible tactile ou libellé n’a été signalé parmi les contrôles ciblés. Le rapport global reste en échec sur des conventions de page marketing, dont sections à hauteur fixe, CTA de clôture et visuels promotionnels. [Révision consultée](https://github.com/Leonxlnx/taste-skill/tree/952435f63acece7d2fcb4b4d3c1786c1c43603e0)
- **Impeccable.** Contexte `PRODUCT.md` et `DESIGN.md` chargé, puis scan du HTML et du CSS de la maquette avec le moteur 0.1.36. Les deux scans sont sortis avec le code 0 et sans signalement. La passe Operate a guidé la simplification de la hiérarchie et la récupération visible du conflit de salle. [Documentation Impeccable](https://impeccable.style/docs/audit/)
- **Chrome.** Six vues vérifiées à cinq largeurs (360, 390, 768, 1024 et 1440 px). Cibles d’onglets de 44 px minimum, aucun débordement horizontal, déplacement clavier et activation, retour et lien direct, filtrage, pagination, état vide et remise à zéro contrôlés. Les vérifications de cette maquette utilisent un jeu fictif.
- **Logo Design Skill.** Trois concepts audités et inspectés à 16, 32 et 64 px. Le signe Passage et sa version compacte ne produisent aucun signalement lors de l’audit SVG. Le navigateur a rendu la planche et l’en-tête définitif. Les tailles des sept PNG, les trois tailles internes de l’ICO et les références du manifeste sont vérifiées. [Révision consultée](https://github.com/kaankiziltug/logo-design-skill/tree/9e92d677c1c4b971c13f492d62d81a3de7d27442)

## Préflight MySQL 8.4 LTS

**État Docker**. L’image `mysql:8.4` était encore indisponible après la fenêtre de vérification. Le résultat pour le conteneur reste à établir. La suite MySQL s’est terminée avec succès sur l’instance Windows 9.4.0 décrite ci-dessous.

Lancer depuis la racine avec Docker démarré et Python 3. Le [script](mysql_preflight.py) crée un conteneur sans réseau et sans port publié. Il charge le [schéma d’essai](mysql-preflight.sql), exécute les scénarios et retire le conteneur. Les connexions de test et les données sont propres à ce conteneur.

```powershell
docker pull mysql:8.4
python docs/validation/mysql_preflight.py
```

Les scénarios couvrent RG15, RG23, RG24, RG30 et RG40. Les courses de confirmation, de salle et de juré surveillent l’attente de verrou InnoDB sur des connexions distinctes. La preuve se limite au schéma d’essai InnoDB. Les migrations Flyway, le démarrage via Connector/J et les transactions déclenchées par l’API relèvent de la recette applicative.

## MySQL installé sur le poste

Le service indiqué sur la capture répond à `127.0.0.1:3306` et annonce MySQL **9.4.0** dans son message de connexion initial. Le port `3307` était libre au moment du contrôle. L’authentification applicative sera validée après création du compte dédié en P02.

La suite complète a réussi sur une **seconde instance 9.4.0 jetable**, en mémoire partagée Windows et sans TCP. Les six contrôles ont vérifié les doublons, la course de confirmation, la référence de convention et le rollback du compteur, les créneaux adjacents, la course de salle et la course de juré sans réservation partielle. La commande utilise le binaire installé et un dossier de données temporaire indépendant.

```powershell
python docs/validation/mysql_preflight.py --native-bin 'C:/Program Files/MySQL/MySQL Server 9.4/bin'
```

## SMTP local et outils

- **Mailpit.** E-mail fictif envoyé via SMTP sur loopback puis retrouvé via l’API de capture. Ce test couvre l’infrastructure SMTP locale. L’intégration Spring Mail et les réessais seront testés en P09. Image testée `axllent/mailpit@sha256:1c0beb8db617aa61841cfcbb166529a6c246f606059038e3b0bf08d609fbfb3d`.
- Versions relevées sur le poste : Java 21.0.8, Maven 3.9.11 (copie isolée), Node 22.18.0, npm 10.9.3 et Docker Engine 29.6.2.

## Suite donnée à cette préparation

Cette section décrit l’état du 9 décembre, avant la réalisation. Les résultats ultérieurs sont dans l’[index des preuves](#index-des-preuves). Les sources Spring Boot et React, les résultats de compilation et de recette, le jeu de démonstration exécutable et les preuves du rapport sont les livrables des tâches P02 à P11. Les instructions de démarrage, critères et scénarios se trouvent dans [le guide Desktop](../CLAUDE-DESKTOP.md), [le plan](../../TASKS.md) et [la recette](../../TESTING.md).

## Performance REC-02

- `rec02-volume.sql` ajoute à `stageensa_demo` 500 étudiants fictifs (`perf.NNN@etu.stageensa.example`) et 2 000 candidatures réparties sur les offres publiées de l’année courante. À exécuter sur une base démo fraîche, jamais sur une base de travail.
- `rec02-mesure.sh` mesure p50, p95 et max de 12 listes (préchauffage 20, mesures 200) avec le backend en profil `demo` lancé sans seed depuis `backend/`, `STAGEENSA_DEMO_PASSWORD` dans l’environnement.
- Résultat du 2026-12-10 (i7-13620H, 16 Go, JDK 21.0.13.1, MySQL 8.4.13) : p95 de 16 à 28 ms, max 40 ms. Relancer le seed ensuite.
