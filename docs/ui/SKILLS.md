# Skills UI et identité pour Claude Code Desktop

Les maquettes sont des interfaces de travail. Leur référence produit est [PRODUCT.md](../../PRODUCT.md), leur système visuel [DESIGN.md](../../DESIGN.md) et leur recette [TESTING.md](../../TESTING.md). Utiliser `/stageensa-ui <écran>` dans une session locale pour retrouver l’ordre de travail. Après installation de nouveaux skills, vérifier leur présence dans la session Code.

| Ressource | Apport appliqué à StageENSA | Usage dans Claude Code Desktop |
| --- | --- | --- |
| UI/UX Pro Max | Recherche sur un outil interne universitaire et sur le filtrage, le clavier et les tableaux mobiles. Reprendre les contrôles natifs, les états vides guidés, les résultats annoncés et les cibles tactiles. Les recommandations de typographie enfantine ne conviennent pas au public. [Source](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill/blob/main/.claude/skills/ui-ux-pro-max/SKILL.md) | Installer via le marketplace ou `npx ui-ux-pro-max-cli init --ai claude` depuis la racine. Interroger le script Python sur une question précise avant l’implémentation d’un écran. |
| Taste Skill | Revue du texte et du rendu Chrome aux tailles 1440, 1024, 768 et 390. La frise et les informations du dossier fournissent le contenu visuel. Les longueurs de section publicitaires et l’obligation de visuels promotionnels ne s’appliquent pas à l’espace connecté. [Source](https://github.com/Leonxlnx/taste-skill) | Skill `design-taste-frontend`. Sur l’interface de gestion, utiliser le diagnostic du rendu pour repérer les défauts concrets. Le contrôle marketing peut être déclenché manuellement sur une copie de la page. |
| Impeccable | Mode Operate avec une seule échelle typographique, un axe de lecture par tâche, un message de conflit lié au champ et des détails de décision à déplier. `PRODUCT.md` et `DESIGN.md` fournissent le contexte. [Source](https://impeccable.style/docs/context/) | Utiliser `/impeccable critique` puis `/impeccable audit` en nommant par exemple le catalogue mobile ou la planification. L’installation officielle `npx impeccable install` propose une intégration automatique. Le détecteur CLI reste utilisable manuellement. [Source](https://github.com/pbakaus/impeccable) |
| Logo Design Skill | Après comparaison de [Passage, Relais et Jalon](logo/CONCEPTS.md), Passage a été choisi et décliné dans le [kit final](logo/kit/README.md). [Source](https://github.com/kaankiziltug/logo-design-skill) | Installer par le marketplace Claude Code ou charger le skill `logo-design` au niveau de ce projet. |

### Commandes du marketplace Claude Code

```text
/plugin marketplace add nextlevelbuilder/ui-ux-pro-max-skill
/plugin install ui-ux-pro-max@ui-ux-pro-max-skill
/plugin marketplace add Leonxlnx/taste-skill
/plugin install taste-skill@taste-skill
/plugin marketplace add kaankiziltug/logo-design-skill
/plugin install logo-design@logo-design-skill
```

La préparation a utilisé des outils tiers dans un dossier isolé et les workflows locaux sont fournis dans `.claude/skills/`. Les commandes ci-dessus sont destinées à la session Claude Code Desktop du binôme. Le portail se construit avec React et les composants du projet. Les scripts de design servent à la conception et à la recette.
