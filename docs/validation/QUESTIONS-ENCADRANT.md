# Questions pour l’encadrant — 12 décembre 2026

Le binôme a désigné l’encadrant pour trancher F1.5. D09 et D11 sont des interprétations du même type : `ARCHITECTURE.md` prévoit de les soumettre à l’encadrant avant de figer le modèle. Chaque question indique la situation actuelle, testée, et l’effet de chaque réponse.

## 1. F1.5 — Gestion du profil (page 4)

L’énoncé décrit « la gestion du profil » et ne détaille que les champs de l’étudiant : CV PDF, compétences et liens professionnels.

**Actuellement.** Seul l’étudiant modifie son profil. L’entreprise gère son équipe de tuteurs, le coordinateur crée les enseignants et l’amorçage crée le coordinateur.

**Question.** Les profils entreprise, enseignant et coordinateur doivent-ils aussi être modifiables par leur titulaire ?

- **Non.** Aucun changement. F1.5 passe à « Conforme ».
- **Oui.** Il faut préciser les champs modifiables pour chaque rôle, par exemple nom, téléphone et fonction ; pour l’entreprise, secteur et ville, ou seulement les coordonnées du responsable. Prévoir un écran « Mon profil » par rôle, des contrôles d’autorisation et des tests. L’adresse de connexion reste non modifiable sans validation (RG1).

## 2. D09 — Barème d’une rectification de PV (RG43, RG46)

Un PV est validé avec la pondération 60/40. La coordination passe ensuite la pondération à 50/50, puis une rectification motivée est demandée.

**Actuellement.** La rectification reprend le barème en vigueur lors de la validation de la version 1 (60/40, note 15,40). Le calcul selon le barème courant (14,50) est affiché à titre d’information. La version 1, le motif et l’auteur sont conservés.

**Question.** Ce « barème figé à l’engagement » vous convient-il, ou faut-il appliquer le barème courant ?

- **Figé.** Aucun changement.
- **Barème courant.** Le changement est réversible, en une ligne dans `DefenseService.writeMinutes`. Il faut ensuite rejouer `MinutesRectificationIT`.

## 3. D11 — Remplacement après annulation d’une convention (RG23)

Un étudiant confirme une offre, puis la convention est annulée avant signature. La candidature reste `CONFIRMEE`.

**Actuellement.** La règle « un seul stage confirmé par type et par année » s’applique à la lettre. Une autre offre du même type ne peut pas être confirmée, et l’interface explique pourquoi en invitant à contacter la coordination.

**Question.** Doit-on autoriser une nouvelle confirmation du même type lorsque la convention précédente est annulée ?

- **Non.** Aucun changement. C’est la lecture littérale de RG23.
- **Oui.** C’est une extension. Il faut définir qui l’autorise (automatiquement, ou par la coordination), le sort de l’offre d’origine (place libérée ou non) et la trace dans l’historique. Il faudra ensuite de nouveaux tests.
