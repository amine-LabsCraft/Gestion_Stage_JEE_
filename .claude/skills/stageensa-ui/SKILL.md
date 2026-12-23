---
name: stageensa-ui
description: Concevoir ou vérifier un écran StageENSA avec UI/UX Pro Max, Taste Skill, Impeccable et le brief de marque lorsque la tâche concerne le logo.
disable-model-invocation: true
argument-hint: "[écran ou parcours]"
---

# Concevoir et vérifier un écran StageENSA

Prends la cible `$ARGUMENTS`. Lis `PRODUCT.md`, `DESIGN.md`, `docs/ui/AUDIT-FRONT-ENSA.md` et les références F/RG correspondantes. Le contexte est un outil de travail. Chaque écran doit donner l’action possible, son échéance et la récupération en cas d’échec.

Pour le portail ENSA, compare le rendu à `docs/ui/ensa/connexion-1440.png` et `docs/ui/ensa/connexion-360.png`. Utilise les couleurs de `frontend/src/styles.css` et les deux logos originaux du dossier public. Les anciennes maquettes vertes et photographies ont une valeur historique. Conserve le parcours métier et les noms accessibles. Sur mobile, vérifie que l’assistant laisse chaque cible libre, y compris au clavier. Pour une revue transverse, suis `docs/ui/PROMPT-CLAUDE-FRONT-ENSA.md`.

1. Interroge UI/UX Pro Max sur le besoin précis, par exemple filtrage accessible, erreur de formulaire ou densité d’un tableau. Adapte les résultats aux étudiants ingénieurs et au personnel de l’école. Vérifie libellés visibles, focus, cibles tactiles et états textuels.
2. Applique la passe Taste Skill au contenu et au rendu. Utilise les données fictives plausibles du projet, les mêmes alignements et la structure du dossier. Inspecte le rendu sur les petits et grands écrans. Traite en priorité chevauchements, débordements, liens et lisibilité. Les critères propres aux pages marketing servent seulement quand la surface a ce rôle.
3. Avec Impeccable en mode Operate, utilise `critique` sur un parcours précis, puis `audit` pour la vérification technique. Corrige le défaut observé, rejoue le navigateur et classe les écarts. Lis `docs/ui/SKILLS.md` pour les commandes et les versions utiles.
4. Pour une demande de logo, utilise Logo Design Skill et `docs/ui/logo/CONCEPTS.md`. Compare les silhouettes monochromes à 16, 32 et 64 px. Prépare les variantes finales après le choix du concept.

Mets à jour DESIGN.md si le principe partagé change. Remets l’écran, les chemins, les tests effectués et les cas restant à valider dans l’application.
