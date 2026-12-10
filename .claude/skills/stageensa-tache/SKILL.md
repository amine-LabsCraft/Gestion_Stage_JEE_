---
name: stageensa-tache
description: Appliquer une tâche StageENSA identifiée dans TASKS.md avec les références F/RG, les tests ciblés et une preuve de recette.
disable-model-invocation: true
argument-hint: "[ID tâche]"
---

# Exécuter une tâche

Prends la tâche `$ARGUMENTS`. Lis `CLAUDE.md`, la ligne et les dépendances dans `TASKS.md`, puis les références dans `docs/TRACABILITE.md` et le PDF. Si l’identifiant est absent, propose la première tâche dont les dépendances sont satisfaites. Lis les documents et les fichiers du module concernés avant d’éditer.

1. Énumère les attentes observables et les cas invalides. Pour les frontières de rôle, d’année, de date et de capacité, définis le contrôle, le résultat HTTP et le résultat persistant attendu.
2. Implémente le chemin normal et les erreurs dans les services, migrations, tests et écrans nécessaires. Réutilise le contrat et les composants existants. Pour un changement d’état, traite atomicité, réessai et concurrence.
3. Lance les scénarios ciblés de `TESTING.md` puis la vérification du module. Inscris la commande, le résultat et la version dans les documents de preuve. Une vérification non exécutée reste en attente.
4. Mets à jour l’état et le contrat si nécessaire. Remets un compte rendu bref avec exigences, fichiers, tests et défauts ouverts.
