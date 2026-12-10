# Diagrammes StageENSA

Les `.puml` sont les sources modifiables. Les SVG s’ouvrent dans un navigateur ou s’insèrent dans le rapport.

| Référence | Source PlantUML | Rendu SVG |
| --- | --- | --- |
| D1 · Cas d’utilisation | [Source](D1-cas-utilisation.puml) | [Rendu](rendered/D1-cas-utilisation.svg) |
| D2 · Classes | [Source](D2-classes.puml) | [Rendu](rendered/D2-classes.svg) |
| D3 S1 · Candidature et confirmation | [Source](D3-S1-confirmation.puml) | [Rendu](rendered/D3-S1-confirmation.svg) |
| D3 S2 · Convention et PDF | [Source](D3-S2-convention.puml) | [Rendu](rendered/D3-S2-convention.svg) |
| D3 S3 · Planification | [Source](D3-S3-planification.puml) | [Rendu](rendered/D3-S3-planification.svg) |
| D4 · Parcours PFE | [Source](D4-activite-PFE.puml) | [Rendu](rendered/D4-activite-PFE.svg) |
| D5 · Offre | [Source](D5-offre.puml) | [Rendu](rendered/D5-offre.svg) |
| D5 · Candidature | [Source](D5-candidature.puml) | [Rendu](rendered/D5-candidature.svg) |
| D5 · Convention | [Source](D5-convention.puml) | [Rendu](rendered/D5-convention.svg) |
| D6 · Modèle relationnel (complément) | [Source](D6-modele-relationnel.puml) | [Rendu](rendered/D6-modele-relationnel.svg) |
| D7 · Composants (complément) | [Source](D7-composants.puml) | [Rendu](rendered/D7-composants.svg) |

Pour régénérer les SVG depuis la racine avec le JAR PlantUML et Graphviz disponibles :

```powershell
java -jar plantuml.jar -charset UTF-8 -tsvg -failfast2 -o rendered 'docs/uml/*.puml'
```
