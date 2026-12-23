# Diagrammes StageENSA

Les `.puml` sont les sources modifiables. Les SVG s’ouvrent dans un navigateur ou s’insèrent dans le [rapport](../RAPPORT.md), au chapitre 3.

L’énoncé (page 9) impose D1 à D5, soit **9 diagrammes** : un diagramme de cas d’utilisation, un diagramme de classes, trois séquences, une activité et trois diagrammes d’états-transitions. La phase 2 cite aussi D6 et D7, fournis en compléments.

| Référence | Contenu attendu par l’énoncé | Source PlantUML | Rendu SVG |
| --- | --- | --- | --- |
| D1 · Cas d’utilisation | Les cinq acteurs de la plateforme | [Source](D1-cas-utilisation.puml) | [Rendu](rendered/D1-cas-utilisation.svg) |
| D2 · Classes | Classes, attributs typés, énumérations, cardinalités, compositions, méthodes métier | [Source](D2-classes.puml) | [Rendu](rendered/D2-classes.svg) |
| D3 S1 · Candidature et confirmation | Candidature, acceptation, confirmation, création de la convention | [Source](D3-S1-confirmation.puml) | [Rendu](rendered/D3-S1-confirmation.svg) |
| D3 S2 · Convention et PDF | Validation d’une convention et génération du PDF | [Source](D3-S2-convention.puml) | [Rendu](rendered/D3-S2-convention.svg) |
| D3 S3 · Planification | Planification avec contrôle des conflits de salle et de jury | [Source](D3-S3-planification.puml) | [Rendu](rendered/D3-S3-planification.svg) |
| D4 · Parcours PFE | Processus PFE de l’offre à la note finale, avec décisions | [Source](D4-activite-PFE.puml) | [Rendu](rendered/D4-activite-PFE.svg) |
| D5 · Offre | Cycle de vie d’une offre | [Source](D5-offre.puml) | [Rendu](rendered/D5-offre.svg) |
| D5 · Candidature | Cycle de vie d’une candidature | [Source](D5-candidature.puml) | [Rendu](rendered/D5-candidature.svg) |
| D5 · Convention | Cycle de vie d’une convention | [Source](D5-convention.puml) | [Rendu](rendered/D5-convention.svg) |
| D6 · Modèle relationnel (complément) | Tables MySQL et relations (complément) | [Source](D6-modele-relationnel.puml) | [Rendu](rendered/D6-modele-relationnel.svg) |
| D7 · Composants (complément) | Composants applicatifs (complément) | [Source](D7-composants.puml) | [Rendu](rendered/D7-composants.svg) |

## Vues par domaine

Trois diagrammes sont trop grands pour une page. `generer.py` en tire des vues plus lisibles, utilisées par le rapport :

| Diagramme | Vues |
| --- | --- |
| D2 | [Ensemble](rendered/D2-classes-vue0.svg), [comptes](rendered/D2-classes-vue1.svg), [organisation annuelle](rendered/D2-classes-vue2.svg), [offres et candidatures](rendered/D2-classes-vue3.svg), [convention et suivi](rendered/D2-classes-vue4.svg), [soutenances](rendered/D2-classes-vue5.svg), [transversal](rendered/D2-classes-vue6.svg) |
| D6 | [Comptes](rendered/D6-modele-relationnel-vue1.svg), [organisation annuelle](rendered/D6-modele-relationnel-vue2.svg), [offres et candidatures](rendered/D6-modele-relationnel-vue3.svg), [convention et suivi](rendered/D6-modele-relationnel-vue4.svg), [soutenances](rendered/D6-modele-relationnel-vue5.svg), [documents et historique](rendered/D6-modele-relationnel-vue6.svg) |
| D4 | [Partie 1, de l’offre à la convention](rendered/D4-activite-PFE-vue1.svg), [partie 2, du stage à la note](rendered/D4-activite-PFE-vue2.svg) |

## Régénérer

`style.iuml` fixe les couleurs et les polices. Depuis la racine, avec Java, le JAR PlantUML et Graphviz (`dot` dans le `PATH`, ou son chemin dans `GRAPHVIZ_DOT`) :

```powershell
python -I docs/uml/generer.py C:\chemin\plantuml.jar
```

Puis convertir les SVG en PDF pour le rapport, avec Chrome installé :

```powershell
node docs/rapport-latex/outils/convertir_svg.mjs
```

## État au 23 décembre 2026

- Les 11 sources ont été relues avec le code, puis les 26 SVG régénérés en une fois. Aucun rendu n’est retouché à la main.
- D6 reprend le schéma réel après la migration V4 : 40 tables, 82 clés étrangères.
- D2 représente les profils, les jetons d’invitation et le code Apogée. Ses énumérations ont les mêmes valeurs que les contraintes `CHECK` de la base.
- D3 cite des routes qui existent et l’ordre réel des verrous. S1 montre qu’un entretien précède toute acceptation (RG18).
- D5 candidature a exactement les transitions de `ApplicationStatus.canMoveTo`. Celles de l’offre et de la convention ont été relues dans `Offer` et `Agreement`.
- D7 montre l’assistant documentaire comme un composant facultatif : aucune exigence n’en dépend.
