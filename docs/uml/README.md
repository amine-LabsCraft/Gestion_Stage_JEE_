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

Pour régénérer les SVG depuis la racine avec le JAR PlantUML et Graphviz disponibles :

```powershell
java -jar plantuml.jar -charset UTF-8 -tsvg -failfast2 -o rendered 'docs/uml/*.puml'
```

## État au 12 décembre 2026

- Les 11 sources ont chacune leur rendu SVG. Un analyseur XML les lit toutes sans erreur.
- Les rendus de **D3 S3** (ordre des verrous : convention, soutenance, salles, jurés) et de **D5 candidature** (garde « non échue » sur l’annulation après une autre confirmation) ont été retouchés à la main, à l’identique de leurs sources. Ces retouches suivent les corrections D03 et D06–D08. Une régénération complète avec PlantUML et Graphviz reste à faire.
- L’extension optionnelle « assistant Passage » (package `chat` et processus Python `backend/rag`) n’est pas représentée sur D7 : elle ne relève d’aucune exigence de l’énoncé. Sa structure est décrite dans [backend/rag/README.md](../../backend/rag/README.md).
- La migration V3 (table `account_token`, colonnes `credentials_version` et `password_changed_at`, courriels chiffrés) est postérieure à ces rendus : D2 et D6 ne la représentent pas encore. Elle est décrite dans [DATABASE.md](../../DATABASE.md#migration-v3--accès-au-compte).
