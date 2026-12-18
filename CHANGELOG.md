# Journal des modifications

## Non publié · lot 0

### C0

Contrôles d'architecture et de couverture, analyse Java, budget du client, formatage des changements, hooks locaux, vérification des contrats et workflows de CI. [Audit initial](docs/lot-0/AUDIT.md).

### C1

- Les enseignants et tuteurs reçoivent une invitation. Les titulaires peuvent réinitialiser ou changer leur mot de passe. Les autres sessions expirent au prochain appel.
- Ruptures déclarées pour les clients de création d'enseignants et de tuteurs, qui doivent retirer le champ `password` de leur requête. [Différences OpenAPI](docs/lot-0/OASDIFF.md).
- Migration additive V3 et nouvelle clé obligatoire `STAGEENSA_MAIL_KEY`. Configurer la clé avant tout démarrage sur une installation existante. Voir le [guide d'exploitation](docs/RUNBOOK.md).
- [Recette locale et limites](docs/lot-0/RECETTE.md) et [galerie des écrans](docs/lot-0/VISUEL.html).
