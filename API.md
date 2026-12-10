# Contrat REST — StageENSA

Préfixe `/api/v1`. Contrat cible à synchroniser avec l’OpenAPI publié par l’application. Dates civiles ISO 8601, heures avec décalage, IDs numériques. L’autorisation combine rôle, propriété, filière, affectation/jury et année. Les actions métier ont un endpoint nommé afin de documenter précisément les transitions autorisées.

| Routes | Opérations principales | Portée |
| --- | --- | --- |
| `/session/csrf`, `/session/login`, `/session/logout`, `/session/me` | Lecture du jeton CSRF, connexion, déconnexion, profil et rôles de session | Invité ou compte connecté selon méthode |
| `/registration/students`, `/registration/companies`, `/me/profile`, `/me/cv` | Inscription, profil, dépôt du CV | Inscription publique, profil propriétaire |
| `/coordination/accounts`, `/coordination/teachers`, `/coordination/companies/{id}/decision` | Liste, activation/désactivation, création enseignant, validation/refus entreprise | Coordinations autorisées, filtrage par filière et périmètre entreprise |
| `/catalog/offers`, `/catalog/offers/{id}`, `/company/offers`, `/company/offers/{id}/submit`, `/coordination/offers/{id}/decision` | Recherche paginée, détail, brouillon, soumission et décision motivée | Étudiant admissible, entreprise propriétaire et coordination de la filière |
| `/offers/{id}/applications`, `/me/applications`, `/company/applications/{id}` | Candidater avec pièces et message, consulter les dossiers accessibles | Étudiant ou entreprise qui publie l’offre |
| `/applications/{id}/review`, `/interview`, `/accept`, `/reject`, `/withdraw`, `/confirm` sous la ressource candidature | Entrer en examen, fixer entretien, accepter, refuser, retirer et confirmer | Transition et propriétaire contrôlés par le service |
| `/agreements`, `/agreements/{id}`, `/agreements/{id}/submit`, `/decision`, `/sign`, `/pdf`, `/amendments` sous la ressource convention | Lire, compléter, soumettre, décider, déposer le PDF signé et gérer un avenant | Parties du dossier, autorisation propre à chaque commande |
| `/internships/{id}/supervision`, `/reports`, `/reports/{reportId}/comments`, `/evaluation`, `/final-report` sous la ressource stage | Affecter, déposer, commenter, évaluer et déposer le rapport final | Coordinateur, étudiant, enseignant encadrant et tuteur assigné selon action |
| `/defenses`, `/defenses/{id}/jury`, `/schedule`, `/my-grade`, `/minutes`, `/minutes/validate`, `/grade-amendments` sous la ressource soutenance | Constituer, planifier, saisir note, lire et valider PV, demander une rectification | Coordinateur du dossier, membre du jury ou étudiant selon action |
| `/notifications`, `/notifications/{id}/read` | Consulter ses notifications, marquer comme lue | Destinataire |
| `/me/dashboard`, `/coordination/dashboard`, `/coordination/exports/{list}`, `/coordination/audit`, `/coordination/years/{id}/parameters`, `/coordination/years/{id}/archive` | Suivi, agrégations, exports CSV, historique, paramètres et archivage | Étudiant concerné ou coordinateur de la filière et de l’année |
| `/documents/{id}` | Télécharger un fichier privé | Autorisation recalculée à partir du dossier lié |

Les listes utilisent `page` à partir de 0 et `size` borné, avec tri stable par clé métier puis ID. Le catalogue accepte `q`, `type`, `city`, `companyId` et `skill`. Les agrégations et exports prennent `yearId` et la filière autorisée. Un identifiant hors périmètre renvoie 404 lorsque l’existence du dossier doit rester privée. Pour une action interdite à un rôle renvoyer 403, pour une session absente ou invalide 401.

Les erreurs de formulaire retournent `application/problem+json`, `status`, `code` stable et `fieldErrors` si applicable. Exemples `409 OFFER_FULL`, `409 DEFENSE_BOOKING_CONFLICT`, `409 YEAR_ARCHIVED`, `400 VALIDATION_ERROR`, `413 DOCUMENT_TOO_LARGE`, `415 PDF_REQUIRED`. Les conflits doivent permettre à l’interface de recharger les données. Une nouvelle requête de confirmation de la même candidature retourne sa convention existante. Un échec transactionnel ne crée pas d’audit de validation ni de notification de succès.

Les téléversements utilisent `multipart/form-data`, limites par type, validation du contenu et noms de téléchargement reconstruits. Les CSV utilisent un encodage UTF-8, échappent séparateurs et guillemets, neutralisent le déclenchement de formules et respectent le même périmètre que le tableau. Les PDF contrôlent autorisation et version, et sont servis en téléchargement.
