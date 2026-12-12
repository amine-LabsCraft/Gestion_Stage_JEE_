# StageENSA — Mission de finalisation pour Claude Code Desktop

Tu travailles dans le dépôt local `projet_jee` avec le binôme de 4e année IID à l’ENSA Khouribga. **Exécute la mission dans le dépôt.** Corrige le backend Spring Boot, raccorde les écrans React, teste les parcours réels et prépare les deux livrables du professeur. Écris en français. Le binôme doit pouvoir expliquer chaque décision, montrer la règle dans le code et reproduire le test. Remise le **4 janvier 2027**, soutenance le **7 janvier 2027**.

## 1. Fixer le périmètre et protéger le travail existant

1. Lis entièrement `Projet_JEE_StageENSA.pdf` à la racine, pages 1 à 10. Utilise les pages 1 à 3 pour les acteurs et les concepts, 4 et 5 pour les fonctionnalités, 6 à 8 pour les règles, 9 et 10 pour les travaux et les livrables. Les exigences explicites du professeur priment sur le code, les documents internes et les propositions de cette mission. Si une page est inaccessible, essaie une autre lecture locale puis indique précisément ce qui reste à vérifier.
2. Lis `CLAUDE.md`, `ARCHITECTURE.md`, `TASKS.md`, `docs/TRACABILITE.md`, `docs/uml/`, `DATABASE.md`, `API.md`, `README.md`, `TESTING.md`, `PRODUCT.md`, `DESIGN.md`, `docs/DEMONSTRATION.md`, `docs/RAPPORT.md` et les deux fichiers du diagnostic cités en section 4. Vérifie les migrations, le code et les configurations de test. Consulte les consignes locales `/stageensa-tache` et `/stageensa-recette` si disponibles.
3. Relève `git status --short --untracked-files=all`, la révision de départ et les différences indexées et locales utiles. Protège les modifications et les nouveaux fichiers du binôme, notamment le frontend, les photos et les diagnostics. Évite toute réinitialisation Git, suppression de données existantes ou réécriture de migration appliquée. Travaille localement, sans publication, envoi réel, déploiement ou changement sur une base personnelle. Garde les secrets dans les variables du processus. Ignore le contenu de `.env` réel et les dossiers privés. Utilise exclusivement des données fictives.
4. Garde le monolithe modulaire actuel, Java 21, Maven Wrapper, Spring Boot 3, Web, Security, Data JPA/Hibernate, Bean Validation, Scheduler, Mail, Flyway, **MySQL 8.4**, OpenPDF, OpenAPI, React, TypeScript, Vite et React Router. Conserve les sessions et la protection CSRF. Réutilise les composants et conventions du dépôt. Limite les nouveaux outils aux besoins démontrés par une exigence ou un test.
5. Chaque modification doit répondre à une référence du sujet, corriger une régression vérifiée ou rendre la remise reproductible. Limite le travail visuel aux corrections nécessaires aux parcours. Garde les autres idées en perspectives. Le tableau des technologies recommandées p. 10 ne justifie aucune nouvelle intégration LLM. Les photos et le logo Passage sont déjà intégrés.

## 2. Travailler par corrections vérifiables

**Avant le premier changement applicatif**, contrôle la conception existante avec la section 7, puis relève l’état initial avec la section 6 sur le code local complet. Vérifie les versions, services, ports, migrations, builds et suites existantes. Si une commande échoue, conserve la cause et les vérifications encore possibles. Un obstacle local à une suite laisse les autres travaux ouverts. Lance les corrections dès cet état initial établi.

Dans `docs/TRACABILITE.md`, conserve les preuves datées et complète les lignes existantes. Utilise une ligne par référence et un lien vers les preuves détaillées. Couvre **36 fonctionnalités** (7 + 4 + 6 + 5 + 4 + 5 + 5) et **48 règles**, puis vérifie séparément UML, code, données, README et rapport.

| Référence et page | Exigence et critère observable | Service, méthode, SQL ou contrainte | Écran et contrat HTTP | Test ou contrôle, résultat et preuve | Écart, correction ou décision | Statut |
| --- | --- | --- | --- | --- | --- | --- |
| RG39, p. 8 | Trois enseignants distincts dont l’encadrant actif | À relever | À relever | D07 à reproduire, puis test nommé | Réaffectation après constitution du jury | Non vérifié |

Cette ligne illustre la méthode. Remplace chaque valeur provisoire par le résultat du dépôt. Attribue à chaque ligne un seul des cinq statuts suivants — **Conforme**, **Partiellement conforme**, **Non conforme**, **Non vérifié** ou **À clarifier**. Une exigence conforme a une preuve actuelle pour chaque partie applicable. Identifie le motif si une colonne est sans objet.

### Cycle de correction par lot

1. Relie l’écart au PDF, à l’écran, à l’API, au modèle et au jeu d’essai. Reproduis-le sur le code initial. Écris ou complète un test qui échoue pour la bonne raison. Si le cas est déjà corrigé, démontre-le et conserve un test pertinent. Si la reproduction échoue, consigne les conditions exactes et approfondis avant de changer le code.
2. Vérifie la transition, la transaction et les droits attendus. Corrige la cause au plus près du domaine. Adapte simultanément contrôleur, DTO, contrat TypeScript, interface et documentation concernés. Ajoute une migration Flyway versionnée uniquement si le schéma évolue. Toute donnée présentée comme réelle par l’interface doit provenir de l’API.
3. Rejoue le test ciblé, un cas de refus et la suite du module. Vérifie l’état réellement persisté et les effets annexes. Répare les régressions et recommence. Garde les assertions utiles, les contrôles d’accès et les validations métier actifs.
4. Note dans `TASKS.md` la référence, les fichiers, la preuve avant/après, le reste et la prochaine action. Donne une mise à jour courte à chaque lot en précisant ce qui est vérifié, ce qui reste et toute difficulté rencontrée. Si la session s’interrompt, laisse un point de reprise précis. Poursuis les lots indépendants pendant un arbitrage. Termine par la recette complète sur la dernière version.

En cas d’ambiguïté métier, recherche d’abord une décision documentée. Indique en une phrase la question, les options, leurs conséquences et le choix réversible actuel dans `ARCHITECTURE.md`. Demande au binôme d’arbitrer les changements de règle. N’attribue une décision à l’encadrant que si une confirmation existe.

## 3. Vérifier les sept modules sur le sujet officiel

Contrôle chaque référence dans le PDF. Les durées, quotas, pondérations et seuils ci-dessous correspondent aux valeurs initiales. Pour les paramètres, applique RG46 dans les services, les écrans, les messages et les tâches automatiques.

### M1 — Comptes et profils · F1.1 à F1.7, RG1 à RG6

- Teste les inscriptions étudiant et entreprise avec les champs demandés, l’unicité de l’e-mail et du numéro d’étudiant, la cohérence filière/niveau, BCrypt et un seul rôle par compte. Vérifie la création des enseignants par la coordination, la connexion, la déconnexion, la validation ou le refus d’entreprise et l’activation ou désactivation. Une entreprise en attente peut se connecter, la publication exige sa validation. Un compte désactivé perd l’accès. Protège la suppression des comptes liés et l’historique.
- Vérifie la modification et la persistance du profil étudiant, des compétences, des liens et du CV PDF, y compris après reconnexion. Pour **F1.5**, la portée de l’édition chez les autres profils reste à confirmer selon `ARCHITECTURE.md`. Conserve les droits actuels pendant l’arbitrage.
- Contrôle côté serveur `ETUDIANT`, `ENTREPRISE`, `ENSEIGNANT` et `COORDINATEUR`. Responsable et tuteur relèvent d’`ENTREPRISE`. Le responsable traite offres et candidatures, le tuteur intervient sur ses stages. Vérifie les périmètres de l’étudiant, de l’entreprise, de l’enseignant encadrant ou juré et du coordinateur de filière, y compris pour chaque fichier, chiffre, action et export. Le système exécute les automatismes.

### M2 — Offres · F2.1 à F2.4, RG7 à RG14

- Vérifie le formulaire complet de F2.1, une entreprise par offre, une ou plusieurs filières, une capacité positive, les dates et les durées en mois. `STAGE_INITIATION` 1–2, `STAGE_ETE` 2–3 et `PFE` 4–6. La date limite doit être strictement postérieure à aujourd’hui et strictement antérieure au début du stage. Teste les bornes et fins de mois.
- Vérifie `BROUILLON → EN_ATTENTE → PUBLIEE → CLOTUREE` et `EN_ATTENTE → REFUSEE → BROUILLON` avec motif, correction et nouveau tour. Applique la stratégie multifilière documentée et teste chaque vote. Après publication, seuls la description complémentaire et le délai de candidature peuvent évoluer selon RG12.
- Catalogue étudiant limité aux offres publiées dans les délais, avec recherche, filtres type/ville/entreprise/compétence, pagination et tri stable. Vérifie l’éligibilité à la candidature. Clôture automatique après la date limite ou lorsque les **confirmations** remplissent les places. Conserve toute offre ayant reçu une candidature.

### M3 — Candidatures · F3.1 à F3.6, RG15 à RG23

- Contrôle CV, lettre, message, suivi, une seule candidature par couple étudiant/offre même après retrait, filière et PFE en dernière année. Par défaut, 5 candidatures actives au maximum. Seuls `SOUMISE`, `EN_EXAMEN` et `ENTRETIEN` consomment ce quota.
- Teste `SOUMISE → EN_EXAMEN → ENTRETIEN → ACCEPTEE` ou `REFUSEE`, retrait `RETIREE` aux étapes autorisées par RG18, motif de refus visible, entretien futur avec lieu ou lien et notification. Refuse les sauts de statut. Distingue la capacité réservée lors de l’acceptation (RG20) de la clôture sur confirmations (RG13).
- Délai initial de 7 jours. Teste la comparaison, la confirmation explicite d’une offre, l’annulation des autres acceptations concernées, la libération des places et l’expiration. Applique la portée documentée de RG22 et RG23, y compris une acceptation unique et deux types de stage. Garantis un seul stage confirmé par type et année, une seule convention par confirmation et une transaction atomique.

### M4 — Conventions · F4.1 à F4.5, RG24 à RG30

- Vérifie la création automatique et la relation un à un. Contrôle étudiant, entreprise, tuteur, dates, sujet, missions et montant mensuel strictement positif si gratification. Teste `BROUILLON → A_VALIDER → VALIDEE → SIGNEE`, refus motivé, correction, resoumission et annulation selon les transitions autorisées.
- Exige la validation avant le début du stage et la signature pour commencer. Vérifie l’alerte au coordinateur à J−7 si la signature manque, le dépôt signé et l’immutabilité de l’original. Toute modification ultérieure passe par un avenant. Vérifie le PDF issu de la version validée, le numéro unique `CONV-ANNEE-NNNN`, le contenu et les droits de téléchargement.

### M5 — Encadrement · F5.1 à F5.4, RG31 à RG36

- À la signature, vérifie exactement un encadrant pédagogique et un tuteur d’entreprise, et le plafond initial de 8 étudiants par enseignant et par année. Teste les affectations simultanées et la réaffectation.
- Rapports au moins tous les 15 jours pendant le stage, dépôt du début jusqu’à la fin + 15 jours. Vérifie les deux bornes et les retards avec alertes étudiant et encadrant. Teste les commentaires horodatés et non supprimables des deux intervenants. Après la date de fin, une seule évaluation par le tuteur désigné, chaque critère de 0 à 20.

### M6 — Soutenances et résultats · F6.1 à F6.5, RG37 à RG43

- Pour le PFE, exige avant planification un rapport final PDF valide (20 Mo initialement). La soutenance se tient après la fin du stage. Vérifie trois enseignants distincts dont l’encadrant, disponibilités, salle, chevauchements partiels et créneaux adjacents de 45 minutes initialement. Contrôle les convocations de l’étudiant et des jurés.
- Chaque juré saisit sa propre note sur 20. PFE initialement à 60 % de la moyenne du jury et 40 % de la note du tuteur. Pour les autres stages, la seule note du tuteur détermine le résultat. Vérifie les données manquantes, les décimales, l’arrondi documenté et les seuils de chaque côté. Sous 10, non admis. À partir de 10, 12, 14 et 16, respectivement Passable, Assez bien, Bien et Très bien. Teste aussi 0, 20 et les valeurs hors domaine.
- Contrôle le PDF du procès-verbal, la validation du coordinateur, le verrouillage des notes et la rectification sur demande motivée et tracée. Vérifie la consultation des résultats par les intéressés.

### M7 — Notifications et pilotage · F7.1 à F7.5, RG44 à RG48

- Pour chaque changement important, vérifie destinataires, message interne, courriel, lien et accès. Contrôle le journal consultable par le coordinateur et la traçabilité des validations et refus avec acteur, date, action, objet et motif applicable.
- Contrôle le tableau étudiant et les graphiques de coordination par agrégations SQL. Vérifie offres, secteurs, villes, conventions en attente, charge et placement. RG47 compte les **étudiants distincts** avec convention `SIGNEE` parmi les inscrits de la filière et de l’année sélectionnées. Avec zéro inscrit, applique le libellé documenté. Compare les chiffres aux requêtes de contrôle et aux exports CSV des étudiants sans stage, conventions et soutenances.
- RG46 impose une table de paramètres modifiable par la coordination. Vérifie durées min/max, quotas, délais, alertes, périodicité et fenêtre des rapports, taille du PDF, durée du créneau, poids totalisant 100 % et seuils ordonnés. Teste une valeur modifiée puis son effet réel sur la bonne année universitaire. Justifie les contraintes structurelles comme les trois membres du jury et le barème sur 20. Préserve les engagements déjà enregistrés selon la politique de versionnement.
- RG48 rend les données archivées consultables en lecture seule. Exerce les services, API, écrans, exports et tâches planifiées, y compris les actions lancées juste avant archivage.

## 4. Rejouer les douze diagnostics et corriger les écarts confirmés

Lis `docs/validation/DIAGNOSTIC-BACKEND.md` et `docs/validation/PassageDiagnosticIT.java`. Les identifiants **D01 à D12** désignent ici les observations du 12 décembre 2026. Les références **D1 à D5** de la section 7 désignent les diagrammes UML. Cite les deux séries avec leur intitulé.

Les observations historiques viennent des services Java et de MySQL. D01 utilise un expéditeur simulé. Les douze méthodes impriment des valeurs et ne valident pas le résultat métier. Garde les originaux comme référence. Dans une copie jetable du backend local, ajoute le fichier de diagnostic sous `src/test/java/ma/ensa/stageensa/`, applique l’isolation de la section 6, puis lance `.\mvnw.cmd -B -ntp "-Dtest=PassageDiagnosticIT" test`. Relève les sorties `OBS`. Vérifie les préconditions si les DTO ou les jeux ont changé.

Dans la suite normale sous `backend/src/test`, transforme les défauts confirmés en assertions de régression. Pour D09 et D11, teste les invariants certains et caractérise la décision ouverte. Ne fige pas une hypothèse comme règle du professeur. Les chemins Java partent de `backend/src/main/java/ma/ensa/stageensa/`. Les solutions proposées ci-dessous peuvent être simplifiées si les mêmes garanties sont prouvées.

#### Priorité 1 — Préserver les archives, les convocations et les décisions

| Cas vérifié | Travail demandé et critère de réussite |
| --- | --- |
| **D12 · Effectif archivé modifié**. Après ouverture de N+1 et archivage de N, supprimer un étudiant sans candidature fait passer l’effectif IID de N de 10 à 9. | Dans `accounts/AccountService.delete`, protège les inscriptions archivées avant la suppression des inscriptions d’un compte. Coordonne la mutation avec `YearAdminService.archive` dans un ordre de verrouillage déterministe. En présence d’une inscription archivée, refuse la suppression physique avec un conflit explicite et propose la désactivation dans l’interface. Compare effectif, taux de placement, historique et contenu métier du CSV avant et après, y compris en concurrence avec l’archivage. Teste aussi une suppression encore autorisée. RG5, RG47 et RG48. |
| **D06 et D10 · Ancien lieu communiqué**. Pour un passage de A101 à A102 à heure fixe, la réservation indique A102 et les quatre notifications indiquent encore A101. Même situation pour un entretien déplacé de la salle Rouge à la salle Verte. | Corrige les clés d’événement de `DefenseService.schedule` et `ApplicationService.scheduleInterview`. Identifie une modification réelle par une révision persistée ou un événement métier équivalent. Un changement de salle, de lien ou d’heure génère une notification par destinataire avec les nouvelles informations. Rejouer exactement la même demande reste sans effet. Vérifie A → B → A, une replanification concurrente, le lien vers la bonne fiche, la boîte interne et Mailpit. F3.4, F6.4, RG21 et RG44. |
| **D07 · Encadrant absent du jury**. Après réaffectation, le nouvel enseignant est actif dans `supervision` et absent de `jury_member`. | Fais coopérer `internships/SupervisionService.assign` et `defenses/DefenseService`. Avant toute modification, préserve le jury de trois personnes incluant l’encadrant courant. Privilégie un refus explicite si l’opération invalide le jury. Utilise la procédure de recomposition existante quand elle est autorisée. Vérifie la disponibilité et les réservations des anciens et nouveaux jurés. Aucune modification silencieuse des notes ou d’un PV validé. Teste avant jury, après jury, après planification, avec une note, puis après PV. RG31, RG39, RG40 et RG43. |
| **D08 · Soutenance avant la fin du stage**. Un avenant approuvé repousse la fin au 30 juin 2027 et laisse la soutenance planifiée au 12 juin. | Dans `agreements/AgreementService.decideAmendment`, revérifie les conséquences à l’approbation, même si elles étaient valides à la demande. Assure la cohérence transactionnelle avec la planification, l’évaluation du tuteur et le PV. Si la date rend le créneau invalide, refuse l’approbation en indiquant comment replanifier. Teste la veille, le jour même, le lendemain, les décisions simultanées et l’absence d’écriture partielle. RG29, RG36 et RG38. |
| **D03 · Acceptation échue**. À l’échéance, le tableau de bord indique zéro proposition. La liste expose encore `ACCEPTEE`. Confirmer une autre offre transforme l’ancienne en `ANNULEE`. | Unifie le calcul d’expiration dans `ApplicationService.confirm`, `expireOverdue`, `ApplicationQueries` et `ReportingQueries`. Distingue l’expiration de l’annulation automatique après un autre choix. Expose le statut effectif et la possibilité de confirmer avant le traitement périodique. L’ancienne proposition ne doit ni figurer dans le résumé des annulations ni consommer une place. Vérifie la dernière seconde, l’instant exact et la seconde suivante avec l’horloge contrôlée, puis deux passages du traitement. RG20, RG22 et RG23. |

#### Priorité 2 — Rendre les parcours cohérents entre modules

| Cas vérifié | Travail demandé et critère de réussite |
| --- | --- |
| **D01 · Envois concurrents**. Deux distributeurs sur une seule ligne produisent deux appels à l’expéditeur simulé, deux succès annoncés et une seule ligne envoyée. | Dans `shared/notify/MailDispatcher.dispatchDue`, assure une prise en charge atomique et récupérable des messages en attente. Effectue l’appel SMTP hors transaction métier. Finalise uniquement les lignes encore détenues en contrôlant le nombre de lignes modifiées. Vérifie deux travailleurs, panne avant envoi, expiration de la réservation, reprises bornées et état final d’échec. Documente la fenêtre d’incertitude si SMTP accepte puis que le processus s’arrête avant l’accusé en base. Mesure séparément les appels simulés et les messages réellement capturés par Mailpit. RG44. |
| **D02 · Pilotage et file désynchronisés**. Le coordinateur IID a voté sur une offre IID/GI. Il voit encore 1 offre à traiter pour 0 dans sa file. | Applique la même définition des décisions restantes dans le compteur et la file, en tenant compte du tour et des filières déjà traitées. Le coordinateur GI conserve sa décision. Vérifie les filtres de la section 5. F2.3, F7.3 et RG6. |
| **D04 · Résultat hors PFE**. Après une évaluation de stage d’initiation à 15/20, le dossier renvoie une note finale et une mention nulles. | Raccorde `GradeCalculator.tutorOnly` au parcours initiation et été. Calcule le résultat avec les critères et seuils applicables, conserve l’historique, expose note, admission et mention à l’étudiant et à la coordination. Pour le cas à 15/20, attendre Bien et Admis avec les seuils initiaux, sans jury ni PV de PFE. Teste les seuils et les moyennes non entières. RG37, RG41 et RG42. |
| **D05 · Deux stages la même année**. Deux conventions signées de types différents donnent une seule convention et une seule échéance d’avancement dans le dossier. | Retire la dépendance à `ORDER BY g.id DESC LIMIT 1` de `ReportingQueries.student`. Expose les stages de l’année et leurs échéances par identifiant stable. Conserve une action prioritaire claire et rends le second dossier accessible. Adapte `Dossier.tsx` et `common/Redirects.tsx`. Chaque notification doit ouvrir la convention ou la soutenance correspondante, même après changement d’année. Vérifie que le placement compte l’étudiant une seule fois. F7.2, RG23 et RG47. |
| **D09 · Modification des coefficients entre deux PV**. Après le passage de 60/40 à 50/50, une rectification de note produit 14,50 au lieu de 15,40 si l’on conserve les coefficients initiaux. | `DefenseService.writeMinutes` relit les paramètres courants. Confronte la règle de gel documentée pour RG46 au cas de la rectification. Vérifie si l’encadrant a confirmé le maintien des poids et seuils du PV initial. À défaut, expose les deux calculs avec une moyenne de jury de 19 et un tuteur à 10. Enregistre la règle appliquée à chaque version. Garde les anciens PDF, le motif, l’auteur et les notes d’origine. Teste un changement de pondération et un changement de seuil. Ne recalcule aucun ancien PV en masse. |
| **D11 · Convention annulée avant signature**. La candidature reste `CONFIRMEE` et une nouvelle confirmation du même type reçoit `TYPE_ALREADY_CONFIRMED`. | Fais expliciter l’effet de l’annulation sur la place, le droit de remplacement, le quota annuel et le suivi. Préserve RG23 tant que la règle de remplacement reste ouverte. Si le service bloque la confirmation, explique le motif à l’étudiant et désactive l’action indisponible. Préserve l’historique. Ne rouvre aucune offre et ne libère aucune place sans règle validée. |

## 5. Raccorder le frontend Passage et le backend

Dans `frontend/src/`, compare `App.tsx`, `api/client.ts`, `api/types.ts`, `features/`, `components/`, `session/` et `lib/` aux contrôleurs, services, requêtes et à la spécification OpenAPI exposée par le serveur lancé. Pour chaque écart, renseigne dans `API.md` ou le bilan de recette l’écran, le rôle, la méthode, l’URL, les filtres, le corps, les champs requis, omis ou nuls, les énumérations, les dates, la pagination, les statuts HTTP et le test correspondant. Conserve les erreurs françaises liées aux champs (`code`, `detail`, `fieldErrors`). Préserve les consommateurs existants lors d’une évolution de contrat. Les routes abrégées ci-dessous ont le préfixe `/api/v1`.

- **Validations.** Dans `Validations.tsx`, vérifie le croisement de `GET /coordination/offers/pending` et `GET /coordination/offers?yearId=…&status=EN_ATTENTE` limité à 500 offres. Utilise une seule lecture serveur paginée pour les actions encore attendues. Aligne `OfferQueries`, `ReportingQueries` et `Dashboard.tsx`. Filtre avant pagination par année, filière autorisée et tour. Déduplique, départage les égalités par identifiant et calcule le total sur toute la sélection. Garde le nombre global par état distinct du nombre de décisions personnelles. Teste 0, 1, 500 et 501 offres, plusieurs années, deux filières du même coordinateur, un vote partiel, un refus motivé, une resoumission et des votes simultanés.
- **Conventions et soutenances.** Vérifie `GET /agreements` et `GET /defenses`, les plafonds de `AgreementQueries.list` et `DefenseQueries.list` et le filtrage React par `programCode`. Rends accessibles tous les résultats autorisés avec `yearId` et `programId` côté serveur, totaux justes et ordre stable. Conserve recherche, état, page et filière au retour d’une fiche. Compare aux exports. Teste aussi un identifiant de filière hors périmètre avec des comptes fictifs.
- **Dossier.** Réconcilie `GET /me/dashboard`, `GET /me/applications`, `Applications.tsx`, `Dossier.tsx` et les redirections. Utilise des identifiants stables d’année et de dossier. Teste deux inscriptions successives, anciens choix, deux conventions et liens directs. Les actions disponibles et échéances dépendent des dates et droits calculés côté serveur. Conserve la comparaison des propositions d’Amine et la confirmation explicite.
- **Entreprise.** Vérifie `/company/offers`, `/company/applications` et `/company/members`, avec filtres d’offre et d’état. Le tuteur accède à ses stagiaires sans charger les candidatures du responsable. Contrôle `AgreementDetail.tsx` et `AgreementControllers.AmendmentRequest` pour `newTutorId` et `newMissions`, la présentation du changement et l’appartenance du tuteur à la décision. Dans `CompanyApplications.tsx`, remplace les délais fixes par les valeurs effectives de l’offre si l’écart persiste.
- **Notifications.** Contrôle `GET /notifications?unreadOnly=true&limit=100`, la borne serveur de 200, le compteur global, le filtre des non-lues, les lectures unitaire et groupée, le lien cible et la disponibilité des messages anciens. Teste le changement de page pendant une lecture. Vérifie les messages de succès et la possibilité de réessayer après une erreur sans dupliquer l’action.

### Qualité à contrôler dans les fichiers touchés

- Préserve les contrôleurs fins, DTO distincts, injection par constructeur, validation d’entrée, gestion centralisée des erreurs, transitions et droits contextualisés en service. Utilise `Clock`, le stockage UTC et les dates civiles `Africa/Casablanca`. Pour les écritures simultanées, vérifie transaction, ordre de verrouillage, contraintes et retour après annulation. Vérifie que les journaux permettent de retrouver une erreur sans exposer secret, pièce ou données personnelles.
- Pour `signatureAlerts` et `lateReportReminders`, contrôle une signature, un dépôt et un archivage pendant l’exécution. Revérifie l’état pertinent avant la notification. Mesure les lectures répétées de paramètres et de commentaires dans `AgreementQueries.detail`. Si nécessaire, compare 1, 10 et 100 rapports avant/après et justifie les index par les plans de requêtes. Conserve l’ordre et le périmètre des résultats.
- Facultatif après la recette essentielle, exécute REC-02 avec `docs/validation/rec02-volume.sql` et `rec02-mesure.sh` uniquement sur une instance jetable vérifiée. Présente volumes, durée, erreurs, p50 et p95 si mesurés. La cible locale de 500 ms appartient au projet. Réserve les optimisations sans défaut démontré, l’industrialisation CI et les procédures avancées de sauvegarde aux perspectives.

## 6. Exécuter la recette avant et après les modifications

Dans `TASKS.md`, le 12 décembre 2026, le dépôt indiquait 48 tests Java, 17 Vitest et 30 Playwright réussis, dont 8 écritures et 1 scénario de captures. Utilise ces nombres comme repère historique. Recompte les tests sur la version examinée, explique toute différence et identifie les tests réellement exécutés.

### A. Isoler et vérifier les services avant les commandes

- Vérifie JDK 21 à jour (le dépôt précise 21.0.13 ou plus récent dans cette série), Maven Wrapper, Node ≥ 22.12, npm, MySQL 8.4, Mailpit et Edge ou Chrome. Identifie les ports et services déjà actifs. Si le JAR ou les dépendances sont utilisés, travaille sur une copie locale propre incluant les sources et les fichiers non suivis pertinents, sans les secrets, et vérifie son équivalence avec le dépôt. Préserve les processus de l’utilisateur.
- **Attention aux deux réinitialisations.** `support/IntegrationTest.java` appelle `flyway.clean()`. `DemoSeeder` recrée le schéma à chaque démarrage avec le seed actif. Crée deux schémas neufs distincts dans une instance temporaire, par exemple `recette_<id>_test` et `recette_<id>_demo`, chacun avec un compte limité à son propre schéma. Vérifie hôte, port, instance, schéma, compte et droits effectifs, notamment avec `SELECT DATABASE(), CURRENT_USER(), @@server_uuid`, avant toute exécution destructive. Un nom de schéma ou un port par défaut ne prouve pas l’isolation. Si la cible reste incertaine, suspends cette commande, prépare une instance isolée et continue les vérifications indépendantes.
- Pour les tests Java, définis explicitement `STAGEENSA_DB_HOST`, `STAGEENSA_TEST_DB_PORT`, `STAGEENSA_TEST_DB_NAME`, `STAGEENSA_TEST_DB_USER` et `STAGEENSA_TEST_DB_PASSWORD`. Isole les variables de la démo dans un autre processus. Utilise uniquement Mailpit local via `STAGEENSA_SMTP_HOST` et `STAGEENSA_SMTP_PORT`. Vérifie aussi son API HTTP, actuellement appelée sur `127.0.0.1:8025` par `NotificationMailIT`. Si ce port est occupé, rends l’URL de test configurable ou isole le service. Vérifie la boîte avant tout test SMTP.

### B. Exécuter les builds et les suites

1. Depuis `backend/`, lance `.\mvnw.cmd -B -ntp clean verify`. Vérifie le code de sortie et les rapports `target/surefire-reports`, qui incluent `*Test` et `*IT`. Contrôle JUnit, Mockito, HTTP Spring, transactions et migrations sur MySQL réel. Vérifie création à vide, redémarrage sans perte et, si une migration a été ajoutée, montée depuis le schéma précédent sur copie synthétique. Distingue compilation, tests unitaires et intégration.
2. Depuis `frontend/`, lance successivement `npm ci`, `npm run lint`, `npm run typecheck`, `npm test` puis `npm run build`. Vérifie Vitest et Testing Library. Contrôle aussi le rendu du build via `npm run preview` avec le bon proxy. Si une commande échoue, consigne le code de sortie, corrige la cause accessible et relance chaque contrôle affecté.
3. Dans un processus dédié à la démo, définis `STAGEENSA_DB_HOST`, `STAGEENSA_DB_PORT`, `STAGEENSA_DB_NAME` (suffixe `_demo`), `STAGEENSA_DB_USER`, `STAGEENSA_DB_PASSWORD`, `STAGEENSA_HTTP_PORT`, `STAGEENSA_APP_URL`, `SPRING_PROFILES_ACTIVE=demo` et un `STAGEENSA_DEMO_PASSWORD` fictif aléatoire d’au moins 8 caractères, partagé uniquement avec Playwright. Sur la cible jetable vérifiée, active `STAGEENSA_DEMO_SEED=true` pour l’amorçage puis lance depuis `backend/` le JAR réellement produit (`java -jar target\stageensa-1.0.0.jar` avec la version actuelle). Redémarre avec `STAGEENSA_DEMO_SEED=false` et vérifie la persistance. Contrôle les données de la section 7 avant les écritures navigateur.
4. Depuis `frontend/`, définis `STAGEENSA_API` sur l’origine de cette API, puis démarre `npm run dev -- --host 127.0.0.1 --port <port_libre> --strictPort` avec le port choisi. Renseigne `STAGEENSA_E2E_URL` avec l’URL exacte de ce Vite. Vérifie `/api/v1/session/me` via le proxy avant puis après connexion et confirme la cible par une donnée propre à cette démo. Une instance déjà ouverte sur 5173 peut pointer ailleurs.
5. Sur ce jeu frais, lance `npm run test:e2e` avec `STAGEENSA_E2E_WRITE=1`, `STAGEENSA_CAPTURES=1` et `STAGEENSA_CAPTURES_DIR` vers un dossier de preuves distinct. Utilise Edge par défaut ou `STAGEENSA_BROWSER=chrome`. Vérifie le chargement des tests écriture et captures. Repars d’une démo jetable fraîche pour chaque campagne d’écriture complète. Ne copie dans le rapport que les captures vérifiées. Arrête uniquement les services temporaires créés pour la recette, puis vérifie le diff final.

### C. Prouver les parcours et les refus

Reprends les scénarios de `TESTING.md`. Vérifie le succès, un refus pertinent et l’absence d’écriture partielle. Associe chaque étape au niveau réellement testé. Les données fictives déjà avancées dans le temps peuvent servir de points de départ. Précise les transitions réellement effectuées et celles préparées par le seed.

| Parcours | Contrôles attendus |
| --- | --- |
| Accès et offre | Inscriptions, profil, entreprise en attente puis validée, création, soumission, refus motivé, correction, publication, catalogue, filtres, pagination et retour au détail. |
| Candidature et convention | Candidature, examen, entretien, acceptation, comparaison d’Amine, confirmation, places libérées, création unique, affectation, complément, validation, PDF et dépôt signé. Vérifie aussi retrait, expiration et avenant. |
| Stage et note | Rapports, commentaire, retard, évaluation, rapport final, jury, conflit puis créneau valide, notes individuelles, calcul, PV, verrouillage, résultat et parcours hors PFE. |
| Pilotage et sessions | Courriels reçus dans Mailpit et notifications internes, historique, chiffres, filtres, trois exports, nouvelle année et archives. Déconnexion, session expirée, désactivation et changement de compte entre onglets. |

- **Transactions.** Utilise deux connexions MySQL indépendantes avec synchronisation pour les doublons de candidature, la dernière place, deux confirmations incompatibles, les numéros de convention, la dernière place d’encadrement, les conflits de salle ou de juré et l’archivage concurrent. Contrôle résultats, lignes, quotas, historique, notifications et ancien créneau en cas d’échec. Rejoue une requête après double clic ou réponse perdue.
- **Temps et automatismes.** Vérifie veille, égalité et lendemain pour les dates civiles, puis juste avant, à l’instant et juste après pour les échéances. Contrôle `Clock`, fuseau et heure affichée. Le profil `test` désactive les tâches planifiées. Exerce les traitements deux fois avec horloge contrôlée puis vérifie leur déclenchement réel sur la démo isolée. Distingue exécution directe et déclenchement par Scheduler. Teste la panne SMTP puis la reprise et recherche le message par destinataire et événement dans Mailpit.
- **Droits et documents.** Contrôle un utilisateur autorisé, un autre compte du même rôle, un autre rôle, une session absente et les accès hors filière ou entreprise. Vérifie validations, doublons, ressource absente, conflits, formulaires, PDF invalide, taille limite puis dépassement, et refus de téléchargement. Ouvre les PDF convention et PV, vérifie texte, accents, numéro, version et rendu. Compare les CSV aux données de contrôle et vérifie les caractères spéciaux. Conserve les anciennes pièces référencées.
- **Interface.** Garde le logo Passage, DM Sans, Lucide, les photos, la connexion, les inscriptions, les menus par rôle et le dossier d’**Amine Ait Ali**. Suis `/stageensa-ui` et `docs/ui/SKILLS.md` pour les écrans touchés. Vérifie les pages clés à 320, 360, 375, 390, 768, 1024, 1440 et 1920 px, puis clavier, focus visible, zoom 200 %, contraste, axe, tableaux et graphiques. Contrôle les URL filtrées, boutons, boîtes de dialogue, chargements, états vides, messages et reprise après coupure simulée. Inspecte les captures, la console et le réseau. Donne la portée réelle de chaque contrôle d’accessibilité.
- **Preuves.** Relie la version testée, la date et le fuseau, la commande, l’environnement, le code de sortie et le résultat à une preuve consultable et expurgée. Distingue tests sur services réels, simulations et inspections manuelles. Garde mots de passe, cookies, jetons et pièces privées hors des preuves. Ne valide aucune suite sur sa seule compilation ou un résultat historique.

## 7. Contrôler les deux livrables du professeur

**Conception, p. 2, 3 et 9.** Le calendrier évoque D1 à D7. La liste détaillée p. 9 et le rapport p. 10 demandent D1 à D5. Vérifie les **neuf diagrammes** correspondants dans `docs/uml/`, leurs rendus, leur lisibilité et leur cohérence avec les services et le schéma. Conserve D6 et D7 existants comme compléments documentés, sous réserve d’une précision de l’encadrant.

| Référence | Ce que le binôme doit pouvoir expliquer |
| --- | --- |
| D1 | Les quatre profils et le système, les cas d’utilisation et les responsabilités. |
| D2 | Les concepts p. 3, types, attributs, méthodes métier, énumérations, cardinalités, associations, compositions et choix d’héritage justifiés. |
| D3 | S1 candidature, acceptation, confirmation et création de convention. S2 validation et génération du PDF. S3 planification et contrôle des conflits de salle et de jury. |
| D4 | Activité complète d’un PFE, depuis la publication jusqu’à la note finale, y compris les branches de refus et de signature. |
| D5 | Trois diagrammes d’états distincts pour l’offre, la candidature et la convention, avec conditions, transitions interdites et effets métier. |

**Livrable 1 — Code et démonstration.** Vérifie les sources frontend et backend, dépendances, migrations, jeu de données et `README.md`. Sur installation vierge, prouve par requêtes SQL **avant les tests d’écriture** au moins **30 étudiants, 10 entreprises, 25 offres et 60 candidatures**. Compte les entreprises distinctes, indépendamment du nombre de comptes de tuteurs. Contrôle la cohérence et la variété des états, les propositions d’Amine, les stages en cours et terminés, les résultats et une archive. Vérifie le lancement depuis le README et la démonstration de `docs/DEMONSTRATION.md` avec les quatre rôles et les deux responsabilités d’entreprise.

**Livrable 2 — Rapport technique.** Mets à jour `docs/RAPPORT.md` selon le plan de la page 10. Vérifie les sept parties, les images et les liens depuis le dossier remis.

1. Introduction et objectifs.
2. Acteurs et fonctionnalités réellement réalisées, avec références Fx.y.
3. D1 à D5 commentés, choix de conception justifiés, associations et historique, tableau de traçabilité des règles inclus ou joint en annexe accessible.
4. Architecture et technologies utilisées.
5. Réalisation, captures commentées et extraits significatifs du code actuel sur les règles de gestion.
6. Tests réellement exécutés et résultats avec limites.
7. Conclusion et perspectives.

Actualise seulement les documents concernés, en particulier `API.md`, `DATABASE.md`, `ARCHITECTURE.md`, `TESTING.md`, `TASKS.md` et `docs/TRACABILITE.md`. Réutilise `docs/validation/` pour le bilan daté et les preuves. Regroupe les constats de compatibilité et de conformité dans les documents existants quand ils couvrent le besoin. Vérifie les chemins relatifs et les extraits après les dernières corrections.

## 8. Décider si la mission est terminée

Avant le verdict, vérifie les fichiers réellement remis, recompte les références sans doublons et compare l’état final à l’état initial. Si un échec est corrigeable, corrige-le et rejoue la suite touchée puis la recette finale. Poursuis jusqu’à épuisement des actions réalisables. Une proposition facultative en perspectives ne bloque pas la remise.

### Verdict unique

- **TERMINÉ** — Les 36 fonctionnalités et les 48 règles ont une preuve de conformité sur la version finale. Les neuf diagrammes, les deux livrables et les volumes de démonstration ont été vérifiés. Les builds, les suites complètes, les parcours et les contrôles requis ont réussi. Chaque diagnostic a une conclusion prouvée. Aucun défaut bloquant ou majeur, test requis ignoré, contrôle obligatoire manquant ou arbitrage affectant la conformité ne reste ouvert.
- **NON TERMINÉ — PARTIEL** — Après les corrections possibles, il reste un écart, un échec ou une preuve requise manquante. Donne les éléments utilisables, la conséquence, le test à reprendre et la prochaine action exacte.
- **NON TERMINÉ — BLOQUÉ** — Tout le travail indépendant réalisable est épuisé et la suite exige une décision humaine, une permission ou une ressource inaccessible. Donne la cause précise, les tentatives, le besoin minimal et la commande ou l’étape de reprise. Réserve ce verdict aux dépendances externes qui empêchent de poursuivre.

Pour F1.5, D09 et D11, indique explicitement si la question touche une obligation ou seulement une extension. Présente séparément la préparation de la démonstration et la conformité de la remise. Évite tout pourcentage global quand des preuves ou décisions manquent.

### Format de ta réponse finale en français

Commence par le verdict et sa justification factuelle en deux phrases. Formule ensuite deux réponses indépendantes, **Remise prête — oui/non** et **Démonstration prête — oui/avec réserves/non**. Donne ensuite les éléments suivants avec des chemins vers les détails.

1. **État initial et changements.** Révision et état local testés, défauts, causes, corrections réelles, fichiers créés ou modifiés, écarts d’API résolus et effets visibles. Distingue ton travail des modifications locales préexistantes.
2. **Conformité.** Donne les nombres par statut pour les fonctionnalités (somme 36) et les règles (somme 48), le bilan par module, les neuf diagrammes, les deux livrables et les quatre volumes SQL mesurés. Cite toutes les références restant ouvertes.
3. **Diagnostics.** Une ligne par D01 à D12, y compris D06 et D10 séparément, avec attendu, avant, après, fichier, test nommé, preuve et décision éventuelle. Utilise `corrigé et vérifié`, `déjà conforme et vérifié`, `écart persistant`, `non reproduit`, `à arbitrer` ou `non exécuté` selon les faits.
4. **Tests.** Pour chaque campagne, remplis le tableau suivant. Sépare les exécutions initiales des finales, les vérifications réelles des simulations et le scénario de captures du nombre d’images. Compte chaque test une seule fois par campagne. Classe un test signalé comme ignoré par le lanceur dans « Ignorés » et un test prévu que le lanceur n’a pas atteint dans « Non exécutés ». Utilise « inconnu » si un décompte manque, « sans objet » pour une compilation et « non lancé » si la commande n’a pas démarré.

| Campagne et suite | Commande et environnement | Réussis | Échecs et erreurs | Ignorés | Non exécutés | Code de sortie | Preuve ou cause |
| --- | --- | --- | --- | --- | --- | --- | --- |
| À remplir | | | | | | | |

5. **Contrôles complémentaires.** Droits par rôle, concurrence MySQL, migrations, PDF, Mailpit, Scheduler, exports, archivage, accessibilité, captures et mesures de performance disponibles. Signale les limites et les vérifications impossibles.
6. **Reste à faire.** Classe chaque point par impact, avec référence PDF, conséquence pour la remise ou la démo, responsable de la décision et prochaine action. Garde les perspectives à part.
7. **Reproduction.** Donne les commandes PowerShell vérifiées depuis la racine, les noms des variables à définir, les URL et un parcours court de soutenance par rôle avec les résultats à montrer. Précise les services arrêtés et ceux réellement accessibles.

**Commence maintenant** par lire le PDF, contrôler l’état du dépôt et préparer l’environnement de test. Enchaîne ensuite les corrections, les preuves et la remise selon cette mission.

---

**Fin de la mission à exécuter.** L’annexe qui suit conserve les ressources graphiques de la refonte Passage pour consultation.

## Ressources et dépôts

Les sections suivantes documentent le travail graphique existant. Les prompts d’image sont conservés à titre de référence. Les visuels sont déjà intégrés.

| Ressource | Rôle dans le lot |
| --- | --- |
| [UI/UX Pro Max](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill/blob/main/.claude/skills/ui-ux-pro-max/SKILL.md) | Préparer les critères pour un portail universitaire à usages publics et connectés, puis vérifier filtres, formulaires et tables mobiles. |
| [Taste Skill](https://github.com/Leonxlnx/taste-skill) | Travailler la composition de l’accès public, puis examiner les captures et l’alignement sur plusieurs largeurs. |
| [Impeccable](https://github.com/pbakaus/impeccable) | Examiner les écrans connectés en mode Operate. Passer par critique, correction, puis audit. |
| [Logo Design Skill](https://github.com/kaankiziltug/logo-design-skill) | Vérifier la lisibilité du logo Passage dans l’en-tête et le favicon. Le kit existe déjà dans le dépôt. |
| [Workflow StageENSA](SKILLS.md) | Suivre l’ordre de travail local. Charger les références dans Claude Desktop ou consulter leur documentation si le skill est absent. |

## Visuels livrés

| Image | Fichier | Usage |
| --- | --- | --- |
| Campus | [1024 × 1536](../../frontend/public/photos/passage-campus.webp) · [640 × 960](../../frontend/public/photos/passage-campus-640.webp) | Déjà intégré à la connexion avec `srcSet` et `sizes`. |
| Atelier | [1200 × 800](../../frontend/public/photos/passage-atelier.webp) | Intégré à l’inscription étudiante. |
| Encadrement | [1200 × 800](../../frontend/public/photos/passage-encadrement.webp) | Intégré à l’inscription entreprise. |

### Prompts de génération

Les visuels ont été produits avec ImageGen intégré et exportés en WebP.

### Campus

Generate a photorealistic editorial photograph for the StageENSA engineering internship portal. Vertical 2:3 portrait composition, like an editorial university prospectus photograph. Two fictional Moroccan engineering students in their early twenties, a young woman and a young man carrying a slim project folder and backpack, talking naturally as they walk through a contemporary Moroccan university engineering campus colonnade, chalk-white rendered concrete, tactile sandstone and deep blue-green metal accents. Architecture has a striking series of deep rectangular openings creating diagonal daylight shadows, with a modest courtyard beyond. Architectural framing is important, people mid-distance occupy the right-center, entirely within the safe central crop. Late-afternoon sun, true-to-life muted blues, earthy ochre, off-white. Authentic everyday contemporary clothes, candid unposed moment, natural skin, shot on location feel, 35mm photo, subtle grain, art-directed but understated. Brand idea of passage from campus to first professional experience, subtly expressed by threshold and light. Vertical real photograph only. No text, no characters rendered as writing, no signage, no logos, no watermark, no UI, no borders.

### Atelier

Generate a landscape 3:2 photorealistic editorial photograph for the StageENSA engineering internship portal, a companion photograph to a quiet Moroccan campus prospectus. In an ordinary university engineering prototyping lab in Morocco, a fictional North African young adult woman engineering intern wears clear protective glasses and is concentrating on measuring a compact prototype fixture with a caliper as a fictional young adult colleague observes from behind her shoulder. Waist-up view, credible tools and hands, orderly but used workbench with restrained equipment, daylight from industrial windows, charcoal navy workwear, steel blue-green, dusty olive and limestone neutrals. Real 35mm documentary style, quiet confidence, candid, subtle texture. Compose the people and working area safely within the central 70% for wide and vertical crops. Pure photograph, no logo, no readable text, no watermark, no UI, no borders, no decorative overlays.

### Studio

Generate a landscape 3:2 photorealistic independent editorial photograph for StageENSA about the mentoring stage of an engineering internship. Bright modest design office in Morocco, fictional young Moroccan engineering student in their twenties sharing a conversation with a fictional experienced Moroccan industry mentor at a work table, reviewing an unlabelled folded technical drawing with a laptop partially visible from behind. A spacious well-lit office with plain mineral plaster, afternoon window light, subtle green-blue clothing accent and textured wood, relaxed working posture, photographic realism, frame from medium distance, off-angle, only two people, hands naturally placed, same subject area retained in center crop. Restrained editorial treatment, no exaggerated business gestures, no official campus identifiers, no readable text, no logos, no watermark, no UI, no borders.
