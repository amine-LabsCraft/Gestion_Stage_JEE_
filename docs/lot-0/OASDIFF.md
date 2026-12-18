# C1 · Différences de contrat

Entrée origin/main (6ef3ea9), contrat régénéré par springdoc sur MySQL V3 avec l'URL locale de référence du dépôt. 80 → 86 chemins et 90 → 96 opérations. Aucune suppression de route.

## Résultat brut de oasdiff 1.46.0

Chemins absolus de la copie de travail omis.

```text
2 changes: 0 error, 2 warning, 0 info
warning [request-property-removed]
    in API POST /api/v1/company/members
        removed the request property `password`
warning [request-property-removed]
    in API POST /api/v1/coordination/teachers
        removed the request property `password`
```

## Vérification des exceptions

Les deux avertissements correspondent à TutorCreation.password et TeacherCreation.password. Le script scripts/contrat.mjs vérifie chaque déclaration nominative dans API.md et ne retire que la propriété concernée de la **copie** de la référence. Il ne modifie ni le contrat livré ni Git. Le contrôle suivant échoue dès WARN, y compris pour un troisième retrait de propriété.

```text
Rupture déclarée dans API.md TeacherCreation.password
Rupture déclarée dans API.md TutorCreation.password
No breaking changes to report, but the specs are different.
Run 'oasdiff diff' to see structural differences.
```

Les six opérations ajoutées et les erreurs sont décrites dans [API.md](../../API.md). Les listes AccountRow et MemberRow exposent en plus invitationPending. Spectral a relevé 0 erreur et 182 avertissements, comme sur main, après documentation des six opérations et de leur groupe. Les commandes sont dans [RECETTE.md](RECETTE.md).
