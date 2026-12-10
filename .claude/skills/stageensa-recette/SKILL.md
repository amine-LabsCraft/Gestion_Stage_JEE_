---
name: stageensa-recette
description: Vérifier une tranche ou la livraison StageENSA à partir de la matrice F/RG, des parcours par rôle et des résultats réellement exécutés.
disable-model-invocation: true
argument-hint: "[portée ou ID tâche]"
---

# Rejouer la recette

Prends la portée `$ARGUMENTS`. Utilise `TESTING.md`, `docs/TRACABILITE.md` et, pour une recette complète, `docs/DEMONSTRATION.md`. Vérifie que les conditions d’essai désignent une base locale isolée, des comptes fictifs et la capture SMTP locale.

1. Inspecte le diff, les règles touchées et leur couverture. Demande à l’agent `stageensa-relecteur` d’examiner les fichiers et les preuves quand une relecture indépendante est utile.
2. Exécute les tests de la portée, puis la suite du module. Pour une vérification complète, lance les parcours dans le navigateur et inspecte les fichiers générés. Conserve les sorties utiles, en retirant toute donnée privée.
3. Mets à jour la traçabilité avec le statut de chaque scénario. Consigne les problèmes restants par gravité, exigence et impact avec les preuves disponibles.
