# Journal des modifications

## Non publié

### Assistant

- L'assistant fonctionne de nouveau. Il cherche les passages localement au lieu d'appeler le modèle d'embeddings NVIDIA, en panne le 22 décembre 2026.
- Réponse médiane d'environ 0,4 seconde. Si NVIDIA ne répond pas, un passage évident est tout de même cité.
- La mention sous le champ de question est retirée.

### Lanceur

- Si le port 8080 est pris par un autre programme, l'API démarre sur le port libre suivant au lieu d'échouer.

### Lancement et comptes de démonstration

- `docs/start-stageensa.ps1` lance tout, vérifie une connexion par profil et affiche les 74 comptes fictifs avec leur mot de passe. `-Accounts` les réaffiche, `-HideAccounts` les masque. `DemoAccountsExporter` fournit la liste, en profil `demo` et sur une base `_demo` seulement.
- Le jeu fictif n'est créé que sur une base vide. Les essais sont conservés sans `-Seed`.
- Le script reconstruit un JAR absent, ancien ou incomplet, et réinstalle les dépendances manquantes du frontend.
- Une [commande unique](docs/RUNBOOK.md#35-tout-lancer-en-une-seule-commande-et-partager-le-port-avec-vs-code) lance le projet et prépare son partage par l'onglet Ports de VS Code.
- Une clé de courriel de secours, protégée par Windows, permet de lancer la démonstration avec un ancien `.env`.

### Corrections et contrôles GitHub

- Catalogue : le champ de recherche reste accordé à l'adresse quand on revient en arrière juste après avoir retiré un critère.
- Tomcat 10.1.63 et Swagger UI 5.36.0, pour des correctifs de sécurité publiés après Spring Boot 3.5.16.
- Workflow GitHub utilisable sans secret. L'analyse OWASP, informative, tourne la nuit ; Trivy bloque les failles critiques à chaque envoi. Deux failles de Spring MVC sans correctif en 6.2, dans des fonctions non utilisées, sont acceptées jusqu'au 31 mars 2027 ([détail](docs/RUNBOOK.md#11-contrôles-de-qualité-et-intégration-continue)).

### Documentation

- README, guide d'exploitation, démonstration et rapport remis en accord avec le code : 39 tables, migrations V1 à V3, 103 tests Java, 26 tests Vitest, invitations et lanceur.

### Lot 0 · C0, contrôles de qualité

Contrôles d'architecture et de couverture, analyse Java, budget du client, formatage des changements, hooks locaux, vérification des contrats et workflows de CI. [Audit initial](docs/lot-0/AUDIT.md).

### Lot 0 · C1, invitations et mots de passe

- Les enseignants et tuteurs reçoivent une invitation. Les titulaires peuvent réinitialiser ou changer leur mot de passe. Les autres sessions expirent au prochain appel.
- Ruptures déclarées pour les clients de création d'enseignants et de tuteurs, qui doivent retirer le champ `password` de leur requête. [Différences OpenAPI](docs/lot-0/OASDIFF.md).
- Migration additive V3 et nouvelle clé obligatoire `STAGEENSA_MAIL_KEY`. Configurer la clé avant tout démarrage sur une installation existante. Voir le [guide d'exploitation](docs/RUNBOOK.md).
- [Recette locale et limites](docs/lot-0/RECETTE.md) et [galerie des écrans](docs/lot-0/VISUEL.html).

## Recette du 12 décembre 2026

Version remise à la recette : 36 fonctionnalités et 48 règles suivies, corrections D01 à D12, assistant Passage, rapport technique. Voir le [bilan de recette](docs/validation/RECETTE-2026-12-12.md).
