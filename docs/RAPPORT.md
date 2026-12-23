# StageENSA — Rapport technique

Équipe : Amine AIT ALI et Yahya ABID · Encadrant : Pr. Noreddine GHERABI · ENSA Khouribga · Module JEE · Année 2026-2027 · Remise le 4 janvier 2027

> Version de travail en Markdown. La version remise est le [rapport PDF](rapport-latex/StageENSA-Rapport-JEE.pdf). Les chiffres et captures proviennent d’exécutions réelles consignées dans le [journal des preuves](../TASKS.md#journal-des-preuves). Les captures, du 23 décembre 2026, montrent la base de démonstration fictive (`docs/rapport/captures/`), jamais les maquettes. Dernière mise à jour : 23 décembre 2026.

## 1. Introduction et objectifs

L’ENSA Khouribga gère aujourd’hui les stages d’initiation, les stages d’été et les projets de fin d’études (PFE) par courriels et tableurs. StageENSA centralise ce cycle, de la publication d’une offre jusqu’au procès-verbal de soutenance, pour quatre profils : étudiant, entreprise (responsable et tuteurs), enseignant et coordinateur de filière.

Objectifs retenus, dans l’ordre de priorité de l’énoncé :

1. rendre chaque changement d’état explicite et contrôlé (offre, candidature, convention, soutenance) ;
2. garantir les invariants simultanés : une place n’est jamais attribuée deux fois, un étudiant ne confirme qu’un stage par type et par an, une salle ou un juré n’est jamais réservé deux fois ;
3. isoler les données par filière, entreprise et affectation (RG6) ;
4. tracer décisions et motifs, notifier les personnes concernées dans l’application et par courriel ;
5. donner au coordinateur un pilotage chiffré, des exports et une archive en lecture seule.

L’énoncé cite les LLM parmi les technologies recommandées, sans qu’aucune fonctionnalité n’en dépende. Le projet propose donc un assistant documentaire **optionnel**, présenté au chapitre 4. L’application fonctionne entièrement sans lui.

## 2. Analyse des besoins

| Acteur | Besoins principaux (références de l’énoncé) |
| --- | --- |
| Étudiant | S’inscrire (F1.1), gérer son profil, sa photo et son CV (F1.5), chercher et filtrer les offres (F2.4), candidater (F3.1), suivre et retirer ses candidatures (F3.2, F3.5), confirmer un stage (F3.6), déposer convention signée, rapports et rapport final (F4.5, F5.2, F6.1), voir son tableau de bord (F7.2) |
| Entreprise | S’inscrire et attendre la validation (F1.2), publier des offres (F2.1, F2.2), traiter les candidatures et planifier des entretiens (F3.3, F3.4), compléter la convention (F4.2), commenter et évaluer via ses tuteurs (F5.3, F5.4) |
| Enseignant | Encadrer, commenter les rapports (F5.3), siéger en jury et noter (F6.5), déclarer ses indisponibilités |
| Coordinateur | Valider comptes, offres et conventions (F1.6, F2.3, F4.3), affecter les encadrants (F5.1), constituer les jurys et planifier (F6.2, F6.3), valider le PV, piloter, exporter et consulter l’historique (F7.3–F7.5), gérer paramètres et années |
| Système | Clore les offres échues (RG13), expirer les acceptations (RG22), alerter avant le début sans signature (RG28), relancer les rapports (RG33), envoyer les courriels en file (F7.1) |

Les 36 fonctionnalités F1.1–F7.5 et les 48 règles RG1–RG48 sont suivies ligne à ligne dans la [matrice de traçabilité](TRACABILITE.md), avec pour chacune la tâche, le diagramme, le scénario de recette et la preuve d’exécution. À la date de ce rapport, **aucune ligne ne reste « à vérifier »**. Les parcours réellement livrés sont résumés au chapitre 6.

## 3. Conception

Les diagrammes sont rédigés en PlantUML (`docs/uml/*.puml`) et rendus en SVG ; leur [index](uml/README.md) donne les sources.

### 3.1 Cas d’utilisation (D1)

![D1 – Cas d’utilisation](uml/rendered/D1-cas-utilisation.svg)

Les cinq acteurs (dont le système, pour les tâches planifiées) partagent trois chaînes : validation (compte, offre, convention), candidature puis confirmation, suivi puis soutenance. Chaque chaîne commence par une validation du coordinateur, ce qui justifie que la publication d’une offre soit bloquée tant que l’entreprise n’est pas validée (vérifié par l’écran au moment 1 de la démonstration).

### 3.2 Classes (D2) et modèle relationnel (D6)

![D2 – Classes](uml/rendered/D2-classes.svg)

Un `Account` porte l’authentification ; les profils `Student`, `CompanyMember`, `Teacher` et le rattachement `coordinator_program` le complètent par composition, ce qui évite une hiérarchie d’héritage artificielle. Les états sont des énumérations (`OfferStatus`, `ApplicationStatus`, `AgreementStatus`, statut de soutenance). L’historique vit dans `audit_event` (append-only) et dans les versions de documents (PV versionné, avenants autonomes).

![D6 – Modèle relationnel](uml/rendered/D6-modele-relationnel.svg)

Le schéma livré compte **40 tables**, gérées par quatre migrations Flyway : `V1` (38 tables), `V2` (données de référence), `V3` (table `account_token` des invitations et réinitialisations) et `V4` (table `account_profile` et code Apogée). Les invariants qui doivent tenir sous concurrence sont portés par la base : unicités (`uq_room_booking_defense`, `uq_teacher_booking`, numéro de convention unique, une notification par événement et destinataire), contrôles (`ck_room_booking CHECK (ends_at > starts_at)`, statuts du courriel sortant) et clés étrangères.

### 3.3 Séquences (D3)

| Séquence | Point clé |
| --- | --- |
| ![D3 S1](uml/rendered/D3-S1-confirmation.svg) | Confirmation : verrou de l’étudiant puis des offres concernées dans un ordre fixe, annulation des autres acceptations et création d’une seule convention brouillon dans la même transaction. |
| ![D3 S2](uml/rendered/D3-S2-convention.svg) | Convention : à la validation, numéro `CONV-AAAA-nnnn` et PDF générés depuis l’instantané validé. |
| ![D3 S3](uml/rendered/D3-S3-planification.svg) | Planification : verrous des salles et jurés triés, détection des chevauchements en intervalles demi-ouverts, rollback complet en cas de conflit. |

### 3.4 Activité PFE (D4) et états (D5)

![D4 – Parcours PFE](uml/rendered/D4-activite-PFE.svg)

| Offre | Candidature | Convention |
| --- | --- | --- |
| ![D5 offre](uml/rendered/D5-offre.svg) | ![D5 candidature](uml/rendered/D5-candidature.svg) | ![D5 convention](uml/rendered/D5-convention.svg) |

Les transitions des diagrammes D5 ont été relues dans le code : par exemple `ApplicationStatus.canMoveTo` n’autorise le refus qu’après un entretien (`ENTRETIEN → REFUSEE`), ce que le seed de démonstration a d’ailleurs rappelé en échouant au premier essai.

### 3.5 Hypothèses et interprétations

Les interprétations des règles ambiguës (validation multi-filière RG7/RG9, délai d’acceptation RG22, tours de soumission RG26, chevauchements RG40, calcul de la note RG41, paramètres versionnés RG46, archive RG48, président du jury distinct de l’encadrant, définition du taux de placement) sont consignées dans [l’architecture](../ARCHITECTURE.md#interprétations-à-confirmer-dans-la-revue-de-conception). **Elles restent à confirmer par l’encadrant** ; une correction devra mettre à jour conception, code et tests associés.

### 3.6 Tableau de traçabilité des règles de gestion

La [matrice complète](TRACABILITE.md) relie chacune des 48 règles à sa page de l'énoncé, à la tâche, au diagramme, au scénario de recette, à la preuve d'exécution et à un statut. La synthèse ci-dessous la regroupe par domaine. Les statuts sont ceux de la recette du 12 décembre 2026.

| Règles | Domaine | Diagrammes | Composants principaux | Tests qui en apportent la preuve | Statut |
| --- | --- | --- | --- | --- | --- |
| RG1–RG6 | Comptes, rôles, accès par filière | D1, D2, D6 | `AccountService`, `Scopes`, `SecurityConfig` | ApiSecurityIT, CatalogAccountsAgreementIT, BusinessRulesIT, ListFiltersIT, DossierCoherenceIT | 6 conformes |
| RG7–RG14 | Offres : cycle, dates, visibilité, clôture | D5 offre, D4 | `OfferService`, `OfferQueries` | BusinessRulesIT, CatalogAccountsAgreementIT, ParcoursPfeIT | 8 conformes |
| RG15–RG24 | Candidatures, places, confirmation | D3 S1, D5 candidature | `ApplicationService`, `Application` | BusinessRulesIT, ConcurrencyIT, DossierPilotageIT, DiagnosticRegressionIT | 10 conformes |
| RG25–RG32 | Convention, PDF, signature, encadrement | D3 S2, D5 convention | `AgreementService`, `PdfService`, `SupervisionService` | BusinessRulesIT, CatalogAccountsAgreementIT, ConcurrencyIT, ParcoursPfeIT | 8 conformes |
| RG33–RG38 | Rapports, commentaires, évaluation, rapport final | D4 | `InternshipService`, `ScheduledJobs` | ParcoursPfeIT, BusinessRulesIT, YearArchiveIT, DossierCoherenceIT | 6 conformes |
| RG39–RG43 | Jury, créneaux, notes, mentions, PV | D3 S3, D4 | `DefenseService`, `GradeCalculator` | GradeCalculatorTest, ConcurrencyIT, ParcoursPfeIT, MinutesRectificationIT | 5 conformes |
| RG44–RG48 | Notifications, historique, paramètres, placement, archivage | D2, D6, D7 | `NotificationService`, `MailDispatcher`, `AuditService`, `ParameterService`, `YearAdminService` | NotificationMailIT, MailDispatcherIT, BusinessRulesIT, YearArchiveIT, ArchivedAccountIT | 5 conformes |

Les 48 règles sont conformes. Côté fonctionnalités, 35 sont conformes et F1.5 est « à clarifier » : le profil est ouvert aux quatre rôles, une portée que l'encadrant doit confirmer. Les interprétations qui restent à confirmer (F1.5, D09 pour RG43 et RG46, D11 pour RG23) sont formulées dans les [questions à l'encadrant](validation/QUESTIONS-ENCADRANT.md).

## 4. Architecture et technologies

![D7 – Composants](uml/rendered/D7-composants.svg)

| Couche | Choix | Raison principale |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 3.5.16 (web, security, data JPA, validation, mail, actuator), Maven Wrapper | Socle demandé ; monolithe modulaire, une transaction par cas d’usage |
| Base | MySQL 8.4.13 LTS (Docker Compose, port 3307), Flyway, isolation READ COMMITTED, stockage UTC | Contraintes et agrégations SQL, verrous `SELECT … FOR UPDATE` |
| Authentification | Session serveur + CSRF (cookie `XSRF-TOKEN`, en-tête `X-XSRF-TOKEN`) | Un seul client navigateur sur la même origine ; révocation immédiate d’un compte désactivé |
| Mots de passe | BCrypt, invitation et réinitialisation par lien à usage unique, courriel en attente chiffré en AES-GCM | Le titulaire est seul à connaître son mot de passe |
| Documents | OpenPDF | Convention et PV générés côté serveur, stockés avec contrôle d’accès |
| Courriels | File `mail_outbox` + Spring Mail, Mailpit en développement | Envoi hors transaction, reprise avec tentatives |
| Interface | React 19, TypeScript 6, Vite 8, React Router 7 | Écrans par fonctionnalité, client API commun, composants accessibles |
| Tests | JUnit 5 sur MySQL réel, Vitest + Testing Library, Playwright (Edge) + axe-core | Concurrence et agrégations vérifiées sur le vrai moteur |
| Documentation d’API | springdoc-openapi : OpenAPI 3.1 sur `/api/v1/openapi`, Swagger UI sur `/api/v1/docs` (lecture publique, essais des routes protégées avec session), copie exportée dans [api/openapi.json](api/README.md) | Outils recommandés par l’énoncé (Swagger/OpenAPI, import Postman) |
| Exploitation | [Script de lancement](start-stageensa.ps1) et [RUNBOOK](RUNBOOK.md) : Compose, API, Vite, comptes fictifs, partage, arrêt, dépannage | Démarrage reproductible le jour de la démonstration |
| Extension LLM (optionnelle) | Assistant Passage : processus Python local (recherche locale, modèle NVIDIA) piloté par Spring (package `chat`), [documentation](../backend/rag/README.md) | Technologie « LLM » citée parmi les recommandations ; aucune fonctionnalité F ni règle RG n’en dépend |

Organisation du code au 23 décembre 2026 : 107 fichiers Java hors tests (environ 12 500 lignes), 50 fichiers TypeScript hors tests (environ 9 800 lignes) et, pour l’extension optionnelle, 4 fichiers Python (473 lignes, tests compris) : un package par fonctionnalité (`accounts`, `offers`, `applications`, `agreements`, `internships`, `defenses`, `reporting`, `shared`, `demo` pour le jeu fictif et `chat` pour l’extension optionnelle). Les contrôleurs convertissent les DTO et délèguent ; les services portent transitions, autorisations contextualisées et verrous ; les requêtes de lecture (`*Queries`) appliquent le périmètre RG6 en SQL. Le temps passe par une `Clock` injectée (`SchoolTime`), ce qui rend les tests et le seed de démonstration déterministes.

## 5. Réalisation

### 5.1 Parcours étudiant

| | |
| --- | --- |
| ![Dossier](rapport/captures/02-etudiant-dossier.png) | **Tableau de bord** (F7.2) : une seule étape courante dans la frise ; quota RG17 (« 1 candidature active sur 5 ») distinct des propositions à confirmer, listées avec leur échéance réelle et l’action « Comparer mes propositions » ; délai de confirmation lu dans les paramètres. |
| ![Catalogue](rapport/captures/03-etudiant-catalogue.png) | **Catalogue** (F2.4) : seules les offres publiées de la filière dont la date limite n’est pas dépassée ; filtres conservés dans l’URL (recherche, pagination, retour arrière, lien direct), focus conservé après Entrée, nombre de résultats annoncé une fois, critères retirables ; sur mobile, filtres regroupés sous « Filtres » avec leur nombre. |
| ![Confirmation](rapport/captures/05-etudiant-confirmation.png) | **Confirmation** (F3.6, RG22–RG23) : la boîte de dialogue annonce les acceptations qui seront annulées. |
| ![Mobile](rapport/captures/06-mobile-etudiant-dossier.png) | **Mobile 375 px** : navigation repliable, aucune barre de défilement horizontale (vérifié sur 22 écrans). |

**Confirmation atomique** — `applications/ApplicationService.confirm` :

```java
years.lockForMutation(target.getYearId());   // année non archivée, verrouillée
lockStudent(actor.id());                      // SELECT … FROM student … FOR UPDATE
em.refresh(target);
if (target.getStatus() == ApplicationStatus.CONFIRMEE) { /* retour idempotent */ }
// verrouille ensuite les offres concernées dans l'ordre croissant des identifiants (TreeSet)
```

Deux confirmations simultanées du même étudiant sont sérialisées par le verrou de la ligne `student` ; l’ordre fixe des verrous d’offres évite les interblocages. `ConcurrencyIT` le vérifie avec deux transactions MySQL réelles.

### 5.2 Parcours entreprise

![Convention à compléter](rapport/captures/08-entreprise-convention.png)

La convention brouillon est créée à la confirmation (F4.1). L’entreprise désigne le tuteur, le sujet, les missions et la gratification (F4.2) ; un montant manquant est refusé avec un récapitulatif d’erreurs relié aux champs (RG25). La soumission envoie la convention à la coordination de la filière.

À la validation, le PDF est composé à partir de l’instantané validé (`AgreementService.renderAgreement`, `PdfService.convention`) : en-tête aux deux logos, numéro `CONV-AAAA-nnnn`, bandeau des dates et de la ville, trois parties, sept articles (objet, période et lieu, missions renumérotées, encadrement, gratification au format « 4 000,00 MAD », statut du stagiaire, avenant), mention « Fait à Khouribga, le … » et cadres de signature nommés ; chaque page porte « Page x / y ». Le procès-verbal de soutenance et les pièces partagent le même en-tête et le même pied de page ; le PV présente les notes du jury en tableau et le résultat (note finale, mention, décision) dans un encadré. Quatre modèles Word de la même charte aident l’étudiant à rédiger ses pièces. Exemples générés sur données fictives : [convention](rapport/exemples/convention-exemple.pdf), [procès-verbal](rapport/exemples/pv-exemple.pdf), [CV](rapport/exemples/cv-exemple.pdf), [lettre](rapport/exemples/lettre-exemple.pdf), [rapport d’avancement](rapport/exemples/avancement-exemple.pdf), [rapport de stage](rapport/exemples/rapport-exemple.pdf).

### 5.3 Coordination : validations, soutenances et PV

| | |
| --- | --- |
| ![Pilotage](rapport/captures/10-coordination-pilotage.png) | **Pilotage** (F7.3) : dossiers à traiter en tête avec une action vers la liste concernée ; offres publiées et répartitions par secteur et par ville sur le même périmètre (statut PUBLIEE, année et filière choisies) ; taux de placement par filière (conventions signées / inscrits), charge des encadrants, exports CSV du même périmètre ; année archivée signalée en lecture seule. |
| ![Validations](rapport/captures/11-coordination-validations.png) | **Validations** (F1.6, F2.3, F4.3) : décisions motivées, notifiées et journalisées. |
| ![Soutenances](rapport/captures/12-coordination-soutenances.png) | **Soutenances** (F6.2, F6.3) : état de préparation calculé par le serveur (`DefenseReadiness`, même règle que la planification) : prêtes à planifier, prérequis manquants (encadrant, jury, rapport final) et planifiées, avec filtres et action adaptée à chaque ligne ; année courante par défaut, années archivées en consultation. |
| ![PV](rapport/captures/13-coordination-pv.png) | **PV** (F6.5, RG41–RG43) : notes du jury, moyenne (60 %), note du tuteur (40 %), note finale et mention, PDF ; demande de rectification motivée en attente de décision. |

**Rejet d’un conflit de planning** — `defenses/DefenseService.requireFree` :

```java
SELECT CONCAT('SALLE#', b.room_id) FROM room_booking b
WHERE b.room_id = ? AND b.starts_at < ? AND b.ends_at > ? AND b.defense_id <> ?
```

Les salles et les jurés sont d’abord verrouillés par identifiants triés (`lockRooms`, `lockTeachers`), puis les chevauchements sont recherchés en intervalles demi-ouverts : deux créneaux adjacents sont permis, tout recouvrement est refusé. L’API renvoie `DEFENSE_BOOKING_CONFLICT` avec la liste des ressources (`SALLE#…`, `JURE#…`, `INDISPONIBILITE#…`) et l’écran l’explique : « Salle A101 de 09 h à 09 h 45 ; Pr. Rachid El Fassi siège dans un autre jury ».

**Calcul de la note** — `defenses/GradeCalculator.pfe` :

```java
BigDecimal jury = mean(juryGrades);
BigDecimal exact = jury.multiply(BigDecimal.valueOf(juryWeight), MC)
        .add(tutorGrade.multiply(BigDecimal.valueOf(tutorWeight), MC), MC)
        .divide(HUNDRED, MC);   // pondérations paramétrées par année (RG46)
```

Le calcul se fait en `BigDecimal` exact ; l’arrondi à deux décimales ne sert qu’à l’affichage et la mention est décidée sur la valeur calculée. Exemple rejoué dans l’interface : notes 14, 16 et 18, tuteur 15 → 0,6 × 16 + 0,4 × 15 = **15,60, mention Bien**.

**Isolement par filière (RG6)** — `defenses/DefenseQueries.list` ajoute `AND g.program_id IN (…filières du coordinateur…)`, un enseignant ne voit que ses jurys et un étudiant que son dossier ; le même principe s’applique aux fichiers, exports et tableaux de bord. Une entreprise qui ouvre `/coordination` obtient « Page introuvable » et l’API répond 403 (test e2e).

### 5.4 Invitations et mots de passe

Le coordinateur crée un enseignant et le responsable d’entreprise ajoute un tuteur sans choisir leur mot de passe (F1.3). Le titulaire reçoit un lien valable 72 heures et choisit lui-même son mot de passe. Un oubli suit le même chemin, avec un lien d’une heure. Chaque profil dispose d’une rubrique Sécurité.

- **Usage unique** : la consommation du lien est une mise à jour conditionnelle sous verrou. Deux essais simultanés ne peuvent pas réussir tous les deux.
- **Rien de lisible en base** : seule l’empreinte SHA-256 du jeton est stockée. Le courriel en attente est chiffré, puis effacé après l’envoi.
- **Périmètre (RG6)** : un renvoi exige une filière commune avec le créateur d’origine, ou d’être responsable de l’entreprise.
- **Discrétion** : la demande d’oubli donne la même réponse, que l’adresse existe ou non.

Ces choix sont détaillés dans la [spécification](specs/invitation.md) et la [décision d’architecture](adr/0001-courriels-sensibles.md).

### 5.5 Profil personnel

![Profil](rapport/captures/16-profil.png)

Chaque utilisateur complète son profil avec une photo, son CIN, son téléphone et son adresse universitaire. Le code Apogée, les compétences, les liens et le CV sont réservés à l’étudiant. Seul le titulaire voit ces données. Le nom des entreprises, enseignants et coordinateurs reste verrouillé, car il figure sur des dossiers validés (RG3). La photo est réencodée par le serveur, ce qui écarte un fichier déguisé et retire ses métadonnées.

### 5.6 Jeu de démonstration

Le profil `demo` (`demo/DemoSeeder`) recrée la base `stageensa_demo` et rejoue un historique fictif **par les services métier** : 42 étudiants, 12 entreprises, 28 offres, 71 candidatures, 18 conventions, 10 soutenances et une année 2025-2026 archivée. Une horloge de démonstration fixe les instants simulés pendant le seed sans jamais dépasser l’heure réelle, puis revient à l’heure système : les dates de la machine ne sont pas modifiées. Le détail et les comptes figurent dans [la démonstration](DEMONSTRATION.md).

## 6. Tests et résultats

**État au 23 décembre 2026**

| Suite | Résultat |
| --- | --- |
| Backend, `clean verify` sur MySQL 8.4 et Mailpit jetables | **115 tests, 0 échec, 0 ignoré** |
| Composants, Vitest | **31 tests** |
| Bout en bout, Playwright sur Chrome | **74 parcours** : 59 de lecture et de décision, 10 d’écriture, 1 de captures, 4 de comparaison visuelle |
| Script de lancement | **17 contrôles** |

Par rapport à la recette du 12 décembre, les nouveaux tests couvrent les règles d’architecture, le cycle de vie des mots de passe, le chiffrement des courriels et l’annuaire de démonstration. La même commande contrôle maintenant la couverture, le format et les défauts connus du code Java. Le détail est dans la [recette du lot 0](lot-0/RECETTE.md). Les campagnes précédentes suivent, dans leur état d’origine.

**Recette du 12 décembre 2026.** Les vérifications de l’interface Passage sur Chrome avec MySQL 8.4 isolé et Mailpit ont donné 48 tests Java, 17 tests Vitest et 30 tests Playwright réussis. Ces derniers comprennent 21 tests de parcours et d’affichage, 8 scénarios d’écriture et 1 scénario de génération des 15 captures. Le contrôle complémentaire des 13 écrans sur quatre largeurs de 320 à 1 440 px a confirmé l’absence de défilement horizontal de la page. Les vérifications automatiques d’accessibilité portent sur les pages et les règles testées.

**Recette de finalisation du 12 décembre 2026.** Les douze écarts D01 à D12 du [diagnostic](validation/DIAGNOSTIC-BACKEND.md) ont été reproduits sur le code d’origine, puis traités. Onze sont corrigés et vérifiés par des tests de régression. D11, le remplacement d’un stage dont la convention est annulée, reste à arbitrer : la lecture littérale de RG23 est conservée et l’interface explique le blocage. Les corrections portent sur :

- la réservation atomique de la file courriel ;
- une file de validation paginée côté serveur et alignée sur le pilotage ;
- l’expiration unifiée des acceptations ;
- le résultat hors PFE issu de l’évaluation du tuteur ;
- l’accès aux deux stages d’une même année ;
- les convocations révisées après changement de salle ou d’entretien ;
- la cohérence du jury après changement d’encadrant ;
- le refus d’un avenant qui dépasserait la soutenance ;
- la rectification du PV avec le barème engagé ;
- l’interdiction de supprimer un compte présent dans une année archivée.

La campagne du socle JEE compte 71 tests Java, 18 tests Vitest et 30 tests Playwright réussis, en écriture et avec captures. Le JAR a été démarré sur une base de démonstration jetable avec amorçage, redémarrage sans amorçage et contrôle des volumes en SQL. Le détail figure dans le [bilan de recette](validation/RECETTE-2026-12-12.md).

L’assistant documentaire Passage complète le sujet. Il restitue les passages sélectionnés avec leurs sources et consulte les compteurs du compte connecté selon les droits existants. La campagne avec cette extension a validé 72 tests Java, 18 tests Vitest, 9 tests Python et 34 scénarios Playwright. Sur 36 000 lectures de l’API métier, toutes les réponses ont abouti. Le temps de réponse au 95e centile atteint 443 ms pour 320 sessions synchronisées et 749 ms pour 400. Les [mesures et captures comparatives](validation/VERIFICATION-PASSAGE.md) précisent le protocole et ses limites.

**Recette initiale du 10 décembre 2026**

Environnement : Windows 11 Pro, JDK 21.0.13.1 (Microsoft Build of OpenJDK), Maven Wrapper, Docker Compose (MySQL 8.4.13, Mailpit), Node 22.18, Microsoft Edge pour Playwright.

| Suite | Commande | Résultat (10 décembre 2026) |
| --- | --- | --- |
| Backend | `cd backend && ./mvnw -B -ntp clean verify`, relancé le 2026-12-12 après les corrections D01–D12 | **BUILD SUCCESS, 71 tests, 0 échec** : ApiSecurityIT 5, ArchivedAccountIT 1, BusinessRulesIT 6, CatalogAccountsAgreementIT 4, ConcurrencyIT 5, DiagnosticRegressionIT 11, DossierCoherenceIT 4, DossierPilotageIT 2, GradeCalculatorTest 15, EndpointSmokeIT 1, ListFiltersIT 1, MailDispatcherIT 5, MinutesRectificationIT 1, NotificationMailIT 3, ParcoursPfeIT 1, CsvTest 3, PdfServiceTest 2, YearArchiveIT 1 |
| Backend, après l’ouverture de Swagger UI | même commande, sur MySQL 8.4 et Mailpit jetables | **BUILD SUCCESS, 73 tests, 0 échec, 0 ignoré** (1 min 23), dont 7 dans ApiSecurityIT ; les 72 précédents incluent le contrôle HTTP de l’assistant |
| Frontend | `npm ci && npm run lint && npm run typecheck && npm test && npm run build` | 0 avertissement ESLint (dont jsx-a11y), TypeScript strict OK, **Vitest 18 tests** (dont le focus du catalogue, le dossier étudiant à deux stages et le résultat hors PFE), build 438 kB JS (126 kB gzip) |
| Bout en bout, lecture | `npx playwright test` | **13 verts** (2026-12-10) : catalogue (focus après Entrée, retour arrière, filtres repliés à 390 px), dossier d’Amine (quota et propositions), filtres d’état de préparation des soutenances ; 4 profils × 22 écrans à 1440 et 375 px sans erreur 5xx ni débordement ; **axe WCAG 2.1 AA : 0 violation** ; clavier (lien d’évitement, focus) ; filtres ; conflit ; refus d’accès |
| Bout en bout, écriture | `STAGEENSA_E2E_WRITE=1 npx playwright test ecritures` | **6 verts**, effets contrôlés en SQL : moment 1 complet, offre créée puis refusée avec motif, comptes, CV et candidature, entretien passé refusé (RG21), convention signée, rapport commenté |
| Démarrage | Deux démarrages sur la base de développement | « Schema up to date. No migration necessary. » |
| Démonstration | Seed relancé plus de dix fois | Volumes identiques à chaque exécution (14 à 18 s) |

Scénarios critiques vérifiés : deux confirmations concurrentes et deux acceptations concurrentes sur la dernière place (une seule réussit), numéro de convention concurrent unique, réservations concurrentes d’une salle et d’un juré, exécution répétée des tâches planifiées sans doublon de notification, échec puis reprise d’un envoi de courriel, écriture refusée sur une année archivée (409 `YEAR_ARCHIVED`), dénominateur nul du taux de placement (« Non calculable »).

Performance (scénario REC-02) : la base de démonstration est enrichie à 542 étudiants et 2 071 candidatures fictifs (`docs/validation/rec02-volume.sql`), puis chaque liste principale reçoit 20 requêtes de préchauffage et 200 requêtes mesurées (`docs/validation/rec02-mesure.sh`, i7-13620H, 16 Go). Le p95 va de 16 à 28 ms sur les 12 listes (tableau de bord 28 ms, comptes 24 ms, candidatures de l’entreprise 23 ms, catalogue 24 ms, export CSV 26 ms) pour une cible de 500 ms. Les réponses restent filtrées par filière : 229 étudiants visibles pour la coordinatrice IID/GI.

Audit des dépendances frontend le 10 décembre : `npm audit` sur le registre officiel, 0 vulnérabilité. Les outils de contrôle ajoutés au lot 0 apportent quatre alertes modérées, limitées à la chaîne de développement ; aucune haute ni critique.

Défauts trouvés par la recette et corrigés avant ce rapport : erreurs SQL de concaténation de blocs de texte et de collation, suppression RG5 bloquée par l’audit d’inscription, listes mêlant les années, filtres du catalogue non reflétés après chargement, lien d’évitement court-circuité, libellés d’en-tête, échéance non minimale. Les défauts backend sont couverts par CatalogAccountsAgreementIT ; le défaut des filtres du catalogue a un test Vitest dont l’échec sans le correctif a été constaté ; les autres sont couverts par la suite Playwright.

Fuseau horaire : le JDK 21.0.8 (tzdata 2025b) plaçait Casablanca à UTC+01 en décembre 2026, alors que Windows et Edge appliquent UTC+00 ; un créneau calculé à 10 h s’affichait à 9 h. Le passage au JDK 21.0.13.1 (tzdata 2026f) a aligné les deux ; les suites ci-dessus ont été rejouées sur ce JDK.

**Limites constatées, non résolues :**

- MySQL 9.4 natif du poste n’a pas été testé : aucun compte dédié n’a été fourni ; seule l’instance Compose 8.4 LTS est vérifiée.
- Les interprétations du § 3.5 attendent la validation de l’encadrant.

## 7. Conclusion et perspectives

Les cinq objectifs de l’introduction sont atteints et prouvés par exécution. Sur les 36 fonctionnalités, 35 sont conformes et F1.5 reste à clarifier, car l’encadrant doit confirmer sa portée. Les 48 règles sont conformes, avec une preuve dans la matrice issue des tests backend sur MySQL, des parcours e2e dans le navigateur ou de contrôles SQL. Les invariants concurrents sont tenus par la transaction et la base. Les quatre profils disposent d’écrans accessibles (0 violation axe) et utilisables sur mobile. Le jeu de démonstration est fictif et relançable.

Prolongements proposés :

- authentification unique de l’établissement ;
- signature électronique de la convention à la place du dépôt d’un PDF signé ;
- export Excel natif en plus du CSV ;
- tableau de bord enseignant consolidé ;
- déploiement conteneurisé avec sauvegardes chiffrées et supervision.

Avant la remise du 4 janvier 2027 :

- faire relire le rapport par le binôme ;
- obtenir la validation des interprétations ;
- répéter la démonstration à partir d’un seed du jour.
