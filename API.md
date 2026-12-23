# Contrat REST — StageENSA

L’extension Passage utilise les routes authentifiées `POST /api/chat`, `POST /api/chat/stream`, `POST /api/ingest` et `GET /api/health`. La [documentation de l’assistant](backend/rag/README.md#contrat-http) précise les événements SSE, les droits et les limites.

Préfixe `/api/v1`. Le contrat exact (87 chemins, 100 opérations) est généré par l’application : Swagger UI sur `/api/v1/docs`, JSON sur `/api/v1/openapi`, copie versionnée dans [docs/api/openapi.json](docs/api/README.md). Cette page en résume les règles. Dates civiles ISO 8601, heures avec décalage, IDs numériques. L’autorisation combine rôle, propriété, filière, affectation/jury et année. Les actions métier ont un endpoint nommé afin de documenter précisément les transitions autorisées.

| Routes | Opérations principales | Portée |
| --- | --- | --- |
| `/session/csrf`, `/session/login`, `/session/logout`, `/session/me` | Lecture du jeton CSRF, connexion, déconnexion, profil et rôles de session | Invité ou compte connecté selon méthode |
| `/session/password/forgot`, `/session/password/check`, `/session/password/set`, `/me/password` | Oubli, contrôle du lien, choix et changement du mot de passe | Public avec CSRF, ou compte connecté pour `/me/password` |
| `/coordination/teachers/{id}/invitation`, `/company/members/{id}/invitation` | Renvoyer une invitation | Coordination partageant une filière avec le créateur, ou responsable de l’entreprise |
| `/registration/students`, `/registration/companies`, `/me/cv` | Inscription, dépôt du CV | Inscription publique, CV propriétaire |
| `/me/profile` (GET, PUT), `/me/photo` (GET, POST, DELETE) | Téléphone, CIN, adresse universitaire et photo pour les quatre rôles ; code Apogée, compétences et liens pour l’étudiant seulement | Titulaire du compte uniquement |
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

## Évolutions du contrat (recette du 12 décembre 2026)

Les routes existantes sont conservées. Les champs ajoutés sont facultatifs pour un client ancien.

| Écran et rôle | Méthode et URL | Filtres et pagination | Réponse | Test |
| --- | --- | --- | --- | --- |
| Validations, coordinateur | `GET /coordination/offers/pending-decisions` | `yearId` (année courante par défaut), `programId` (vide hors périmètre), `page` ≥ 0, `size` 1–100 (20 par défaut). Filtre avant pagination, ordre `submitted_at, id`. | `{ items: PendingOffer[], page, size, total }` ; `total` porte sur toute la sélection. `GET /coordination/offers/pending` reste disponible. | `DossierCoherenceIT` (D02) |
| Pilotage, coordinateur | `GET /coordination/dashboard` | inchangé | `pendingOffers` = total de la file ci-dessus pour la même année et filière | `DossierCoherenceIT` (D02) |
| Conventions, tous rôles | `GET /agreements` | `yearId`, `programId` (intersection avec le périmètre), `status`, `q` (nom, entreprise, référence, numéro ; jokers échappés). Plus de plafond de 500 lignes ; ordre `start_date DESC, id DESC`. | `AgreementRow[]` | `ListFiltersIT` |
| Soutenances, coordinateur et jurés | `GET /defenses` | `yearId`, `programId`. Plus de plafond de 500 lignes. | `DefenseRow[]` | `ListFiltersIT` |
| Dossier étudiant | `GET /me/dashboard` | inchangé | `admitted` ; `internships[]` (`agreementId`, `offerType`, `status`, `reference`, `companyName`, dates, encadrant, tuteur, rapports, `defenseId`, `finalGrade`, `mention`, `admitted`, `resultBasis` `JURY_ET_TUTEUR` ou `TUTEUR`, `deadlines[]`). Liens d’échéance `/dossiers/{agreementId}` et `/soutenances/{defenseId}`. | `DossierCoherenceIT` (D04, D05), `Dossier.test.tsx` |
| Détail de convention | `GET /agreements/{id}` | inchangé | `tutorResult { finalGrade, mention, admitted }` pour un stage hors PFE évalué, sinon `null` | `DossierCoherenceIT` (D04) |
| Mes candidatures | `GET /me/applications` | inchangé | `status` effectif (`EXPIREE` dès `expiresAt <= now`), `canConfirm`, `confirmBlockedReason` | `DiagnosticRegressionIT` (D03, D11) |
| Candidatures reçues, entreprise | `GET /company/applications` | `status=ACCEPTEE` exclut les échues ; `status=EXPIREE` les inclut avant le traitement périodique | `ApplicationRow[]` | `DiagnosticRegressionIT` (D03) |

Documentation : Swagger UI est désormais lisible sans session. `GET /api/v1/docs` redirige vers `/api/v1/swagger-ui/index.html`, ouvert en lecture seule (méthode GET uniquement), comme le contrat `GET /api/v1/openapi`. Toutes les routes métier restent protégées. Test : `ApiSecurityIT.documentationSwaggerAccessibleSansSessionSansOuvrirLApi`.

Nouveaux codes `409` : `ACCOUNT_ARCHIVED` (suppression d’un compte présent dans une année archivée ; la désactivation reste possible, RG48), `JURY_SUPERVISOR_MISSING` (nouvel encadrant absent du jury ou président, RG39), `MINUTES_LOCKED` et `GRADES_ENTERED` (changement d’encadrant ou avenant après notes ou PV), `DEFENSE_BEFORE_END` et `EVALUATION_BEFORE_END` (avenant qui repousserait la fin au-delà de la soutenance ou de l’évaluation, RG36, RG38).

Les téléversements utilisent `multipart/form-data`, limites par type, validation du contenu et noms de téléchargement reconstruits. Les CSV utilisent un encodage UTF-8, échappent séparateurs et guillemets, neutralisent le déclenchement de formules et respectent le même périmètre que le tableau. Les PDF contrôlent autorisation et version, et sont servis en téléchargement.

## Contrôle automatique du contrat

Spectral contrôle le contrat et oasdiff le compare à celui de `origin/main`. Toute rupture doit être déclarée ici par son nom et reconnue par `scripts/contrat.mjs`.

**Rupture déclarée** : **ProfileUpdate.phone** (`PUT /me/profile`) impose un format de téléphone, par exemple `+212 6 00 00 00 00`. Une valeur vide efface le numéro. Un texte libre, accepté auparavant, renvoie `400 VALIDATION_ERROR`.

## Invitations et mots de passe (C1)

**Ruptures déclarées** : **TeacherCreation.password** et **TutorCreation.password** sont retirés. Pour créer un enseignant ou un tuteur, envoyer seulement `fullName`, `email` et `department` ou `jobTitle`. Les codes de création ne changent pas.

`AccountRow` et `MemberRow` ajoutent `invitationPending`. Les mots de passe existants restent valides à la connexion.

Toutes les mutations exigent le jeton CSRF, même les appels publics. Ne jamais placer un lien ou un mot de passe dans une adresse, un exemple ou un journal HTTP.

| Méthode et chemin sous /api/v1 | Corps | Accès et résultat |
|---|---|---|
| POST /session/password/forgot | email | Public, adresse syntaxiquement valide. 202 vide indépendant de l'existence et de l'état. Trois émissions par heure glissante par compte. |
| POST /session/password/check | token | Public. 200 avec purpose et maskedEmail. 410 TOKEN_INVALID pour un lien absent, périmé, utilisé ou inconnu. |
| POST /session/password/set | token, newPassword | Public. 204, ou 410 TOKEN_INVALID. N'ouvre aucune session. |
| PUT /me/password | currentPassword, newPassword | Compte connecté. 204 et rotation de la session ou 400 CURRENT_PASSWORD_INVALID. |
| POST /coordination/teachers/{id}/invitation | aucun | Coordination partageant une filière avec le créateur initial. 204. |
| POST /company/members/{id}/invitation | aucun | Responsable de l'entreprise du tuteur. 204. |

Erreurs, au format `application/problem+json` :

| Code HTTP | Cas |
| --- | --- |
| 400 | Mot de passe refusé : `PASSWORD_TOO_SHORT`, `PASSWORD_TOO_LONG`, `PASSWORD_TOO_WEAK` ou `PASSWORD_PERSONAL` |
| 401 | Session absente alors qu’elle est requise |
| 403 | Jeton CSRF absent ou rôle non autorisé |
| 404 | Invitation hors périmètre, ou qui n’est plus en attente |
| 410 | `TOKEN_INVALID` : lien expiré, utilisé, révoqué ou inconnu |

Un changement de mot de passe annule tous les liens du compte et ferme ses autres sessions au prochain appel. Voir la [spécification](docs/specs/invitation.md) et les [différences avec la version précédente](docs/lot-0/OASDIFF.md).
