# Rapport LaTeX — StageENSA

[`StageENSA-Rapport-JEE.pdf`](StageENSA-Rapport-JEE.pdf) est le rapport technique (livrable 2) mis en forme comme un rapport de PFE. Il comprend une page de garde aux logos de l'USMS et de l'ENSA Khouribga, une dédicace et des remerciements, un résumé et un abstract, des tables, une liste des abréviations, six chapitres, une conclusion, une bibliographie et trois annexes. Il suit le plan en sept parties imposé par l'énoncé ; la correspondance figure dans l'introduction générale.

## Structure

| Élément | Contenu |
| --- | --- |
| `StageENSA-Rapport-JEE.tex` | Document principal : mise en page, couleurs, styles, ordre des parties |
| `pages/` | Page de garde, pages préliminaires, abréviations, bibliographie |
| `chapitres/` | Introduction générale, chapitres 1 à 6, conclusion générale |
| `annexes/` | A. Matrice de traçabilité, B. Installation et exécution, C. Démonstration |
| `generes/` | Tableaux F et RG produits depuis `docs/TRACABILITE.md` (ne pas modifier à la main) |
| `outils/generer_tables.py` | Générateur des tableaux de `generes/` |
| `figures/` | Logos, diagrammes UML convertis en PDF vectoriel, captures, exemples de PDF générés |

## Recompiler

Depuis la racine du projet, régénérer d'abord les tableaux si `docs/TRACABILITE.md` a changé :

```powershell
python -I docs/rapport-latex/outils/generer_tables.py
```

Puis compiler avec [Tectonic](https://tectonic-typesetting.github.io/), qui télécharge lui-même les paquets nécessaires :

```powershell
cd docs/rapport-latex; tectonic -X compile StageENSA-Rapport-JEE.tex
```

Avec MiKTeX ou TeX Live, `xelatex StageENSA-Rapport-JEE.tex` deux fois donne le même résultat. Le document utilise les polices TeX Gyre Termes et Heros ainsi que DejaVu Sans Mono, toutes fournies avec les distributions TeX. Le projet est aussi compilable sur Overleaf, avec le compilateur XeLaTeX.

Les diagrammes de `figures/uml/` viennent de `docs/uml/rendered/*.svg`. Après une [régénération](../uml/README.md#régénérer), les reconvertir avec Chrome installé :

```powershell
node docs/rapport-latex/outils/convertir_svg.mjs
```

## Pages en paysage

`\planche{fichier}{légende}{label}` place une figure seule sur une page horizontale, juste après la page en cours. `\deuxplanches` en met deux côte à côte. Ne pas les appeler avant un extrait de code qui passe d'une page à l'autre : la page horizontale couperait l'extrait.

## À compléter avant la remise

- Faire relire la dédicace et les remerciements, qui sont personnels.
- Mettre à jour les chiffres (tests, statuts) si une nouvelle recette est menée, puis recompiler.
