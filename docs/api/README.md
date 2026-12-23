# Contrat OpenAPI

[`openapi.json`](openapi.json) est la description OpenAPI 3.1 générée par springdoc à partir des contrôleurs Spring. L'export du 23 décembre 2026, en profil `demo`, contient 87 chemins et 100 opérations, routes de l'assistant comprises. Seul le serveur déclaré a été remplacé par `http://127.0.0.1:8080`. Voir [la comparaison avec main](../lot-0/OASDIFF.md). Le PDF recommande Swagger/OpenAPI et Postman pour la documentation et les tests d'API.

| Usage | Comment faire |
| --- | --- |
| Consulter en direct | http://127.0.0.1:8080/api/v1/docs (Swagger UI, publique). Pour essayer une route protégée, se connecter dans l'application puis ouvrir http://127.0.0.1:5173/api/v1/docs. |
| Lire le JSON en direct | http://127.0.0.1:8080/api/v1/openapi (public) |
| Postman | Import, puis `docs/api/openapi.json`, ou l'URL ci-dessus. Pour un POST, lire d'abord `GET /api/v1/session/csrf`, se connecter par `POST /api/v1/session/login`, puis renvoyer dans l'en-tête `X-XSRF-TOKEN` la valeur du cookie `XSRF-TOKEN` (elle change à la connexion). Exemple dans le [README](../../README.md#15-api). |
| Mettre à jour la copie | API lancée : `Invoke-WebRequest http://127.0.0.1:8080/api/v1/openapi -OutFile docs\api\openapi.json` |

Le contrat fonctionnel (portée, rôles, pagination, erreurs `application/problem+json`, évolutions de C1) est décrit dans [API.md](../../API.md). Les routes de l'assistant sont décrites dans [backend/rag/README.md](../../backend/rag/README.md#contrat-http).

Après toute modification d'un contrôleur ou d'un DTO, régénérer cette copie : elle ne se met pas à jour toute seule.
