# Documentation de StageENSA

Ce dossier regroupe la conception, le rapport, les preuves de recette et l'exploitation de StageENSA, la plateforme de gestion des stages et des PFE de l'ENSA Khouribga. L'énoncé `Projet_JEE_StageENSA.pdf` prévaut sur tous ces documents.

## Par où commencer

| Besoin | Document ou commande |
| --- | --- |
| Tout lancer d'un coup (MySQL, Mailpit, API, interface) | `.\docs\start-stageensa.ps1`, ou un double-clic sur [`start-stageensa.cmd`](start-stageensa.cmd) |
| Revoir les comptes fictifs et leur mot de passe | `.\docs\start-stageensa.ps1 -Accounts` |
| Partager l'application avec l'onglet Ports de VS Code | [RUNBOOK.md, § 3.5](RUNBOOK.md#35-tout-lancer-en-une-seule-commande-et-partager-le-port-avec-vs-code) |
| Tout arrêter | `.\docs\start-stageensa.ps1 -Stop`, ou [`stop-stageensa.cmd`](stop-stageensa.cmd) |
| Lancer à la main, comprendre chaque étape, dépanner | [RUNBOOK.md](RUNBOOK.md) |
| Dérouler la démonstration de soutenance | [DEMONSTRATION.md](DEMONSTRATION.md) |
| Lire le rapport remis | [StageENSA-Rapport-JEE.pdf](rapport-latex/StageENSA-Rapport-JEE.pdf) |
| Savoir ce qui a changé récemment | [CHANGELOG.md](../CHANGELOG.md) |

## Correspondance avec les livrables obligatoires du PDF (page 10)

| Exigence de l'énoncé | Où la trouver |
| --- | --- |
| **Livrable 1** · Code source du frontend React | [`frontend/`](../frontend) |
| **Livrable 1** · Code source du backend Spring Boot | [`backend/`](../backend) |
| **Livrable 1** · Jeu de données de démonstration (au moins 30 étudiants, 10 entreprises, 25 offres, 60 candidatures) | Profil `demo` (`backend/.../demo/DemoSeeder.java`) : 42 étudiants, 12 entreprises, 28 offres, 71 candidatures. Volumes mesurés en SQL dans [validation/RECETTE-2026-12-12.md](validation/RECETTE-2026-12-12.md). Contenu dans [DEMONSTRATION.md](DEMONSTRATION.md). |
| **Livrable 1** · README avec les instructions d'installation et d'exécution | [README racine](../README.md), complété par [RUNBOOK.md](RUNBOOK.md) et le [script de lancement](start-stageensa.ps1) |
| **Livrable 2** · Rapport technique en 7 parties | [Rapport PDF mis en forme](rapport-latex/StageENSA-Rapport-JEE.pdf) (LaTeX, format rapport de PFE, [sources](rapport-latex/README.md)) et sa version de travail [RAPPORT.md](RAPPORT.md) (détail ci-dessous) |
| Conception · Diagrammes D1 à D5 (et compléments D6, D7, cités pour la phase 2) | [uml/](uml/README.md) : 11 sources PlantUML et leurs rendus SVG |
| Conception · Tableau de traçabilité des règles de gestion | [TRACABILITE.md](TRACABILITE.md) : 36 F et 48 RG, avec statut et preuve |
| Technologies recommandées · Swagger / OpenAPI, Postman | Swagger UI servie par l'API, contrat exporté dans [api/openapi.json](api/README.md), importable dans Postman |
| Technologies recommandées · LLM | Extension optionnelle « assistant Passage » : [backend/rag/README.md](../backend/rag/README.md). Aucune fonctionnalité F ni règle RG ne l'exige. |

### Plan du rapport et sections correspondantes

| Partie imposée | Section de [RAPPORT.md](RAPPORT.md) | Sources |
| --- | --- | --- |
| 1. Introduction et objectifs | § 1 | — |
| 2. Analyse des besoins : acteurs, fonctionnalités Fx.y | § 2 | [TRACABILITE.md](TRACABILITE.md) |
| 3. Conception : D1 à D5 commentés, choix justifiés, traçabilité des RG | § 3.1 à 3.5 | [uml/](uml/README.md), [ARCHITECTURE.md](../ARCHITECTURE.md), [DATABASE.md](../DATABASE.md) |
| 4. Architecture et technologies | § 4 | [ARCHITECTURE.md](../ARCHITECTURE.md), [API.md](../API.md) |
| 5. Réalisation : captures commentées, extraits de code | § 5 | [rapport/captures/](rapport/captures), [rapport/exemples/](rapport/exemples) |
| 6. Tests et résultats | § 6 | [TESTING.md](../TESTING.md), [validation/](validation/README.md) |
| 7. Conclusion et perspectives | § 7 | [validation/QUESTIONS-ENCADRANT.md](validation/QUESTIONS-ENCADRANT.md) |

## Contenu du dossier

| Élément | Rôle | Statut |
| --- | --- | --- |
| [README.md](README.md) | Cet index | Livrable (navigation) |
| [RUNBOOK.md](RUNBOOK.md) | Lancement automatique et manuel, partage, tests, arrêt, dépannage, variables | Livrable (exploitation) |
| [start-stageensa.ps1](start-stageensa.ps1), [start-stageensa.cmd](start-stageensa.cmd), [stop-stageensa.cmd](stop-stageensa.cmd) | Lancement et arrêt de l'ensemble. Journaux dans `.run/`. | Outil |
| [rapport-latex/](rapport-latex/README.md) | Rapport final en LaTeX et son PDF ([StageENSA-Rapport-JEE.pdf](rapport-latex/StageENSA-Rapport-JEE.pdf)) : page de garde USMS / ENSA, résumé, abstract, 6 chapitres, annexes | **Livrable 2** (version remise) |
| [RAPPORT.md](RAPPORT.md) | Rapport technique en 7 chapitres, version Markdown de travail | Livrable 2 (source) |
| [TRACABILITE.md](TRACABILITE.md) | Matrice F et RG, avec conception, tests, preuve et statut | Conception, chapitre 3 du rapport |
| [DEMONSTRATION.md](DEMONSTRATION.md) | Jeu fictif, comptes, déroulé en six moments, recettes constatées | Démonstration du 7 janvier 2027 |
| [uml/](uml/README.md) | D1 à D7 en PlantUML, leurs rendus SVG et les vues par domaine | Conception |
| [api/](api/README.md) | Contrat OpenAPI exporté depuis l'application lancée | Documentation d'API |
| [rapport/captures/](rapport/captures) | 16 captures Playwright de référence utilisées par le rapport | Chapitre 5 |
| [rapport/exemples/](rapport/exemples) | Convention, PV, CV, lettre et rapports PDF générés sur données fictives | Chapitre 5 |
| [modeles/](modeles/generer_modeles.py) | Générateur des quatre modèles Word proposés dans l'application (`frontend/public/modeles/`) | Outil |
| [validation/](validation/README.md) | Recettes datées, diagnostics D01 à D12, mesures de performance, questions ouvertes | Chapitre 6 |
| [lot-0/](lot-0/RECETTE.md) | [Audit](lot-0/AUDIT.md), [plan](lot-0/PLAN.md), [recette](lot-0/RECETTE.md), [différences de contrat](lot-0/OASDIFF.md) et [galerie d'écrans](lot-0/VISUEL.html) des contrôles de qualité (C0) et des invitations (C1) | Évolution après la recette du 12 décembre |
| [specs/invitation.md](specs/invitation.md) | Règles de l'invitation et du mot de passe | Conception |
| [adr/](adr/0001-courriels-sensibles.md) | Décision sur la protection des liens envoyés par courriel | Conception |
| [ui/](ui/SKILLS.md) | Maquettes HTML, identité visuelle et logo, consignes d'interface | Conception de l'interface |
| [CLAUDE-DESKTOP.md](CLAUDE-DESKTOP.md), [PROMPTS.md](PROMPTS.md), [ui/REFONTE-CLAUDE.md](ui/REFONTE-CLAUDE.md) | Consignes de travail données aux assistants de code pendant le projet | Historique, hors livrable |

## Documents à la racine du projet

| Document | Contenu |
| --- | --- |
| [README.md](../README.md) | Présentation, installation, démonstration, tests (Livrable 1) |
| [ARCHITECTURE.md](../ARCHITECTURE.md) | Décisions, packages, invariants de concurrence, interprétations à confirmer |
| [DATABASE.md](../DATABASE.md) | Modèle MySQL, contraintes et index |
| [API.md](../API.md) | Contrat REST `/api/v1`, évolutions, codes d'erreur |
| [TESTING.md](../TESTING.md) | Stratégie et scénarios de recette |
| [TASKS.md](../TASKS.md) | Plan P01 à P11 et journal des preuves |
| [CHANGELOG.md](../CHANGELOG.md) | Journal des modifications |
| [PRODUCT.md](../PRODUCT.md), [DESIGN.md](../DESIGN.md) | Référence produit et système visuel |
| [CLAUDE.md](../CLAUDE.md) | Règles de travail du dépôt |

## Points ouverts

- **F1.5** (portée du profil pour les rôles autres qu'étudiant), **D09** (barème d'une rectification de PV) et **D11** (remplacement après annulation de convention) attendent la décision de l'encadrant : [validation/QUESTIONS-ENCADRANT.md](validation/QUESTIONS-ENCADRANT.md).
- Swagger UI (`/api/v1/docs`) et le contrat JSON (`/api/v1/openapi`) sont publics depuis le 12 décembre 2026. Les essais de routes protégées demandent une session : voir [RUNBOOK § 8](RUNBOOK.md#8-dépannage).
- Régénérer les diagrammes demande PlantUML et Graphviz : voir [uml/README.md](uml/README.md).

- Le lot 0 est ouvert : C0, C1 et le lanceur sont livrés, C2 à C12 restent à traiter ([plan](lot-0/PLAN.md)).

## Règles de confidentialité

Toutes les personnes, entreprises, adresses (`*.stageensa.example`) et pièces sont fictives. Les secrets restent dans `.env` et `backend/rag/.env`, non versionnés. Le mot de passe commun de la démonstration s'affiche uniquement dans le terminal local. Aucun document de ce dossier ne doit contenir de mot de passe, de clé, de jeton ou de donnée réelle.
