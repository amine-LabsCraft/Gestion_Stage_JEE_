<p align="center">
  <img src="docs/ui/logo/passage.svg" alt="Logo StageENSA" width="72">
</p>

<h1 align="center">StageENSA</h1>

<p align="center">
  <strong>Plateforme web de gestion des stages et des projets de fin d’études (PFE)</strong><br>
  ENSA Khouribga · Projet JEE · Année universitaire 2026-2027
</p>

<p align="center">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-007396">
  <img alt="Spring Boot 3.5" src="https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F">
  <img alt="React 19" src="https://img.shields.io/badge/React-19-61DAFB">
  <img alt="TypeScript" src="https://img.shields.io/badge/TypeScript-strict-3178C6">
  <img alt="MySQL 8.4" src="https://img.shields.io/badge/MySQL-8.4%20LTS-4479A1">
  <img alt="Tests" src="https://img.shields.io/badge/tests-73%20JUnit%20%C2%B7%2018%20Vitest%20%C2%B7%2030%20Playwright%20%2B%204%20RAG-success">
</p>

---

## Sommaire

1. [En une minute](#1-en-une-minute)
2. [Aperçu en images](#2-aperçu-en-images)
3. [Qui fait quoi ? Les quatre profils](#3-qui-fait-quoi--les-quatre-profils)
4. [Le parcours d’un stage, de l’offre au procès-verbal](#4-le-parcours-dun-stage-de-loffre-au-procès-verbal)
5. [Cycles de vie (machines à états)](#5-cycles-de-vie-machines-à-états)
6. [Règles métier importantes](#6-règles-métier-importantes)
7. [Architecture technique](#7-architecture-technique)
8. [Modèle de données](#8-modèle-de-données)
9. [Sécurité et isolement des données](#9-sécurité-et-isolement-des-données)
10. [Installation pas à pas](#10-installation-pas-à-pas)
11. [Lancer la démonstration](#11-lancer-la-démonstration)
12. [Consulter la base de données](#12-consulter-la-base-de-données)
13. [Tests et qualité](#13-tests-et-qualité)
14. [Organisation du dépôt](#14-organisation-du-dépôt)
15. [Documentation détaillée](#15-documentation-détaillée)
16. [Auteurs](#16-auteurs)

---

## 1. En une minute

Dans une école d’ingénieurs, un stage passe par beaucoup de mains : l’**étudiant** cherche une offre, l’**entreprise** recrute, le **coordinateur de filière** valide la convention, un **enseignant** encadre puis siège au jury, et une note finale clôt le dossier. Sans outil commun, tout circule par courriel et tableur : places réservées deux fois, conventions perdues, salles de soutenance en conflit.

**StageENSA** réunit tout le parcours dans un seul dossier partagé :

| Étape | Ce que fait la plateforme |
| --- | --- |
| Offres | L’entreprise publie, le coordinateur valide par filière, l’étudiant ne voit que les offres ouvertes de sa filière |
| Candidatures | Pièces jointes, entretien, acceptation, plafond de 5 candidatures actives, confirmation d’un seul choix |
| Convention | Générée automatiquement, complétée par l’entreprise, validée par la coordination, PDF signé déposé |
| Suivi | Encadrant affecté, rapports d’avancement commentés, évaluation du tuteur |
| Soutenance | Jury de 3 enseignants, créneau sans double réservation de salle ni de juré, notes, PV en PDF |
| Pilotage | Tableau de bord, exports CSV, historique d’audit, année archivée en lecture seule |

> Chaque écran répond à trois questions : **où en est le dossier, qui doit agir, et avant quelle date ?**

---

## 2. Aperçu en images

Captures du 12 décembre 2026 générées par Playwright sur la base de démonstration. La [connexion](docs/rapport/captures/01-connexion.png) et les inscriptions utilisent des [photos générées](docs/ui/REFONTE-CLAUDE.md#visuels-livrés). Toutes les données sont fictives.

| Espace étudiant | |
| --- | --- |
| ![Dossier étudiant](docs/rapport/captures/02-etudiant-dossier.png) | **Mon dossier** : frise du parcours PFE avec une seule étape en cours, quota « 1 candidature active sur 5 », propositions à confirmer avec leur échéance et bouton « Comparer mes propositions ». |
| ![Catalogue](docs/rapport/captures/03-etudiant-catalogue.png) | **Catalogue des offres** : recherche, filtres type / ville / entreprise / compétence conservés dans l’URL, état de chaque candidature affiché sur l’offre. |
| ![Confirmation](docs/rapport/captures/05-etudiant-confirmation.png) | **Confirmation** : avant de confirmer, la boîte de dialogue annonce les autres acceptations qui seront annulées. |

| Entreprise et enseignant | |
| --- | --- |
| ![Offres entreprise](docs/rapport/captures/07-entreprise-offres.png) | **Offres de l’entreprise** : brouillons, offres en validation, publiées ou clôturées, places restantes. |
| ![Convention](docs/rapport/captures/08-entreprise-convention.png) | **Convention** : tuteur, sujet, missions, gratification, puis dépôt du PDF signé. |
| ![Jurys](docs/rapport/captures/09-enseignant-jurys.png) | **Jurys de l’enseignant** : soutenances à venir et saisie de sa propre note. |

| Coordination | |
| --- | --- |
| ![Pilotage](docs/rapport/captures/10-coordination-pilotage.png) | **Pilotage** : dossiers à traiter en tête, offres publiées, taux de placement par filière, charge des encadrants, répartitions par secteur et ville, exports CSV. |
| ![Soutenances](docs/rapport/captures/12-coordination-soutenances.png) | **Soutenances** : compteurs « Prêtes à planifier », « Prérequis manquants », « Planifiées », filtres et action adaptée à chaque ligne. |
| ![PV](docs/rapport/captures/13-coordination-pv.png) | **Procès-verbal** : notes du jury (60 %), note du tuteur (40 %), note finale, mention et PDF. |

| Sur téléphone (375 px) | |
| --- | --- |
| <img src="docs/rapport/captures/06-mobile-etudiant-dossier.png" alt="Dossier sur mobile" width="260"> | L’action attendue et sa date restent visibles en premier. Aucun écran ne défile horizontalement (vérifié automatiquement sur 22 écrans). |

Exemples de documents produits par l’application : [convention](docs/rapport/exemples/convention-exemple.pdf), [procès-verbal](docs/rapport/exemples/pv-exemple.pdf).

---

## 3. Qui fait quoi ? Les quatre profils

```mermaid
flowchart LR
    E(["Étudiant"])
    S(["Entreprise<br/>responsable ou tuteur"])
    T(["Enseignant<br/>encadrant et juré"])
    C(["Coordinateur<br/>de filière"])

    E -- "consulte les offres,<br/>candidate, confirme" --> P[("StageENSA")]
    S -- "publie des offres,<br/>traite les candidatures,<br/>complète la convention" --> P
    T -- "commente les rapports,<br/>note en jury" --> P
    C -- "valide, affecte, planifie,<br/>pilote et exporte" --> P
```

| Profil | Peut faire | Ne peut pas faire |
| --- | --- | --- |
| **Étudiant** | Profil, CV et compétences ; catalogue ; candidatures avec CV et lettre ; confirmer une proposition ; déposer ses rapports ; suivre sa soutenance | Voir les offres d’une autre filière, dépasser 5 candidatures actives |
| **Entreprise** (responsable) | Gérer l’équipe et les tuteurs ; créer et soumettre des offres ; examiner, convoquer en entretien, accepter ou refuser ; compléter et signer la convention | Publier sans validation, refuser sans motif |
| **Entreprise** (tuteur) | Commenter les rapports de son stagiaire ; saisir l’évaluation du tuteur | Voir les autres stagiaires |
| **Enseignant** | Suivre ses encadrés, commenter les rapports, déclarer ses indisponibilités, noter en jury | Voir les jurys dont il n’est pas membre |
| **Coordinateur** | Valider entreprises, offres et conventions de **ses** filières ; affecter les encadrants ; constituer les jurys ; planifier ; valider les PV ; gérer comptes, années et paramètres ; exporter | Agir sur une autre filière, modifier une année archivée |

---

## 4. Le parcours d’un stage, de l’offre au procès-verbal

```mermaid
flowchart TD
    A["L’entreprise crée une offre<br/>(brouillon)"] --> B{"Validation<br/>par filière"}
    B -- refusée avec motif --> A
    B -- publiée --> C["L’étudiant candidate<br/>CV + lettre de motivation"]
    C --> D["Examen puis entretien"]
    D -- refus motivé --> X(["Fin de la candidature"])
    D -- acceptation --> F["Proposition à confirmer<br/>sous 7 jours"]
    F -- délai dépassé --> Y(["Proposition expirée"])
    F -- confirmation --> G["Convention créée automatiquement<br/>les autres acceptations sont annulées"]
    G --> H["Convention complétée<br/>tuteur, sujet, missions, gratification"]
    H --> I{"Validation<br/>de la convention"}
    I -- à corriger --> H
    I -- validée --> J["PDF généré puis<br/>convention signée déposée"]
    J --> K["Encadrant affecté<br/>rapports commentés"]
    K --> L["Rapport final<br/>évaluation du tuteur"]
    L --> M["Jury de 3 enseignants<br/>créneau sans conflit"]
    M --> N["Notes du jury<br/>→ note finale et mention"]
    N --> O(["Procès-verbal validé (PDF)"])
```

À chaque étape, une **notification interne** et un **courriel** (capturé par Mailpit en développement) préviennent la personne qui doit agir, et l’action est inscrite dans l’**historique d’audit**.

### Zoom : la confirmation d’un choix, sans double réservation

Deux clics simultanés ne doivent jamais créer deux conventions ni dépasser le nombre de places. La confirmation se fait dans **une seule transaction MySQL** avec des verrous pris dans un ordre fixe :

```mermaid
sequenceDiagram
    autonumber
    actor Et as Étudiant
    participant UI as Interface React
    participant API as ApplicationService
    participant DB as MySQL (transaction)

    Et->>UI: « Confirmer ce stage »
    UI->>API: POST /api/v1/applications/{id}/confirm
    API->>DB: verrouille l’année (non archivée)
    API->>DB: SELECT … FROM student FOR UPDATE
    API->>DB: verrouille les offres concernées (ordre croissant des id)
    API->>DB: vérifie : statut ACCEPTEE, échéance, places restantes
    API->>DB: candidature → CONFIRMEE, autres acceptations → ANNULEE
    API->>DB: crée la convention (BROUILLON) + audit + notifications
    DB-->>API: COMMIT
    API-->>UI: convention n°…, acceptations annulées
    UI-->>Et: confirmation affichée
```

Un second appel identique renvoie le même résultat (opération idempotente). Le test `ConcurrencyIT` le vérifie avec deux transactions réelles en parallèle.

---

## 5. Cycles de vie (machines à états)

Toute transition non listée est refusée par le serveur avec un message explicite.

**Offre**

```mermaid
stateDiagram-v2
    [*] --> BROUILLON
    BROUILLON --> EN_ATTENTE : soumise à validation
    EN_ATTENTE --> PUBLIEE : validée pour la filière
    EN_ATTENTE --> REFUSEE : refusée avec motif
    REFUSEE --> BROUILLON : corrigée
    PUBLIEE --> CLOTUREE : date limite passée ou places pourvues
```

**Candidature** (les états SOUMISE, EN_EXAMEN et ENTRETIEN comptent dans le plafond de 5)

```mermaid
stateDiagram-v2
    [*] --> SOUMISE
    SOUMISE --> EN_EXAMEN
    EN_EXAMEN --> ENTRETIEN
    ENTRETIEN --> ACCEPTEE
    ENTRETIEN --> REFUSEE : motif obligatoire
    SOUMISE --> RETIREE : retirée par le candidat
    EN_EXAMEN --> RETIREE
    ENTRETIEN --> RETIREE
    ACCEPTEE --> CONFIRMEE : choix du candidat
    ACCEPTEE --> ANNULEE : autre proposition confirmée
    ACCEPTEE --> EXPIREE : délai de confirmation dépassé
```

**Convention**

```mermaid
stateDiagram-v2
    [*] --> BROUILLON : créée à la confirmation
    BROUILLON --> A_VALIDER : complétée et soumise
    A_VALIDER --> VALIDEE : validée, PDF généré
    A_VALIDER --> REFUSEE : à corriger, motif obligatoire
    REFUSEE --> BROUILLON : reprise pour correction
    VALIDEE --> SIGNEE : PDF signé déposé
    SIGNEE --> [*]
```

Une convention peut être annulée à tout moment avant sa signature (état `ANNULEE`).

**Soutenance**

```mermaid
stateDiagram-v2
    [*] --> JURY_CONSTITUE : 3 enseignants, encadrant inclus
    JURY_CONSTITUE --> PLANIFIEE : salle et créneau libres, rapport final déposé
    PLANIFIEE --> PV_VALIDE : notes saisies, PV validé
```

Les diagrammes UML complets (cas d’utilisation, classes, séquences, activités, états, composants) sont dans [`docs/uml`](docs/uml/README.md), par exemple :

| Cas d’utilisation | Activité du PFE |
| --- | --- |
| ![D1](docs/uml/rendered/D1-cas-utilisation.svg) | ![D4](docs/uml/rendered/D4-activite-PFE.svg) |

---

## 6. Règles métier importantes

Les valeurs sont des **paramètres par année universitaire** (table `rule_parameter`), modifiables par la coordination et historisés.

| Règle | Valeur par défaut |
| --- | --- |
| Durée d’une offre | Initiation 1-2 mois · Été 2-3 mois · PFE 4-6 mois |
| Candidatures actives par étudiant (RG17) | **5** au maximum (SOUMISE, EN_EXAMEN, ENTRETIEN) |
| Délai pour confirmer une proposition | **7 jours** |
| Étudiants par encadrant | **8** au maximum |
| Rapports d’avancement | Tous les **15 jours** (tolérance 15 jours) |
| Jury | **3** enseignants, créneau de **45 minutes** |
| Rapport final | PDF, **20 Mo** au maximum |
| Note finale | **60 %** moyenne du jury + **40 %** note du tuteur, sur 20 |
| Mentions | Passable ≥ 10 · Assez bien ≥ 12 · Bien ≥ 14 · Très bien ≥ 16 |

Autres garanties :

- **Pas de double réservation** : une salle ou un enseignant ne peut pas être dans deux soutenances qui se chevauchent. Deux créneaux qui se touchent (10 h – 10 h 45 puis 10 h 45 – 11 h 30) sont acceptés.
- **Calcul exact des notes** en `BigDecimal` : l’arrondi ne sert qu’à l’affichage, la mention est décidée sur la valeur exacte.
- **Année archivée en lecture seule**, y compris pour les tâches planifiées : toute écriture est refusée avec le code `YEAR_ARCHIVED`.
- **Fuseau de Casablanca** pour toutes les dates affichées. Le stockage est en UTC.

La correspondance complète entre les 36 fonctionnalités, les 48 règles et le code est dans [`docs/TRACABILITE.md`](docs/TRACABILITE.md).

---

## 7. Architecture technique

```mermaid
flowchart LR
    subgraph Navigateur
        R["React 19 + TypeScript<br/>React Router<br/>(frontend/)"]
    end

    subgraph Serveur["Spring Boot 3.5 · Java 21 (backend/)"]
        direction TB
        SEC["Spring Security<br/>session + CSRF"]
        CTRL["Contrôleurs REST<br/>/api/v1/** (DTO)"]
        SRV["Services métier<br/>transitions, règles, verrous"]
        Q["Requêtes de lecture<br/>JdbcTemplate"]
        JPA["Entités JPA<br/>Spring Data"]
        PDF["OpenPDF / PDFBox<br/>convention, PV"]
        JOB["Tâches planifiées<br/>expirations, relances"]
        OUT["File de courriels<br/>(mail_outbox)"]
        SEC --> CTRL --> SRV
        SRV --> JPA
        CTRL --> Q
        SRV --> PDF
        JOB --> SRV
        SRV --> OUT
    end

    DB[("MySQL 8.4 LTS<br/>schéma géré par Flyway")]
    MAIL["Mailpit<br/>SMTP de développement"]

    R -- "JSON /api/v1<br/>(proxy Vite en dev)" --> SEC
    JPA --> DB
    Q --> DB
    OUT -- SMTP --> MAIL
```

| Couche | Choix | Pourquoi |
| --- | --- | --- |
| Interface | React 19, TypeScript strict, Vite, CSS sans framework | Écrans accessibles (WCAG 2.1 AA vérifié par axe), un module par fonctionnalité |
| API | Spring Boot 3.5, contrôleurs minces | Les contrôleurs convertissent les DTO et délèguent : toute la logique est dans les services |
| Métier | Services transactionnels | Transitions d’état, autorisations contextualisées, verrous `SELECT … FOR UPDATE` |
| Lecture | `JdbcTemplate` | Listes et tableaux de bord filtrés par filière directement en SQL |
| Données | MySQL 8.4 LTS + Flyway | Contraintes `CHECK`, clés étrangères, index uniques : les invariants tiennent même en cas d’accès concurrent |
| Documents | OpenPDF (génération), PDFBox (contrôle des PDF déposés) | Convention et PV générés depuis la version enregistrée du dossier |
| Courriels | File `mail_outbox` + Mailpit | Aucun envoi réel en développement ; un échec SMTP ne bloque pas l’action métier |
| Temps | `Clock` injectée | Tests et démonstration reproductibles (« aujourd’hui » maîtrisé) |

Chaque fonctionnalité a son propre package Java : `accounts`, `offers`, `applications`, `agreements`, `internships`, `defenses`, `reporting`, `shared` (sécurité, erreurs, PDF, audit, notifications) et `demo` (jeu de données fictif).

---

## 8. Modèle de données

38 tables, créées par la migration `V1__schema.sql`. Vue simplifiée des tables principales :

```mermaid
erDiagram
    PROGRAM ||--o{ ENROLLMENT : "inscrit"
    ACADEMIC_YEAR ||--o{ ENROLLMENT : "pour l’année"
    ACCOUNT ||--o| STUDENT : "profil étudiant"
    STUDENT ||--o{ ENROLLMENT : ""
    COMPANY ||--o{ COMPANY_MEMBER : "responsables, tuteurs"
    ACCOUNT ||--o| COMPANY_MEMBER : ""
    COMPANY ||--o{ OFFER : "publie"
    OFFER }o--o{ PROGRAM : "ouverte à (offer_program)"
    OFFER ||--o{ APPLICATION : "reçoit"
    STUDENT ||--o{ APPLICATION : "envoie"
    APPLICATION ||--o{ INTERVIEW : "planifie"
    APPLICATION ||--o| AGREEMENT : "confirmée en"
    AGREEMENT ||--o| SUPERVISION : "encadrant"
    AGREEMENT ||--o{ PROGRESS_REPORT : "rapports"
    AGREEMENT ||--o| DEFENSE : "soutenance"
    DEFENSE ||--o{ JURY_MEMBER : "3 jurés"
    DEFENSE ||--o| ROOM_BOOKING : "salle"
    DEFENSE ||--o{ JURY_GRADE : "notes"
    DEFENSE ||--o| MINUTES : "PV"
```

Tables transverses : `document` et `document_content` (fichiers déposés et générés), `notification`, `mail_outbox`, `audit_event`, `rule_parameter`, `room`, `teacher_booking` (indisponibilités).

Modèle relationnel complet : [`DATABASE.md`](DATABASE.md) et [diagramme D6](docs/uml/rendered/D6-modele-relationnel.svg).

---

## 9. Sécurité et isolement des données

```mermaid
flowchart LR
    Q["Requête HTTP"] --> A{"Session valide ?"}
    A -- non --> U["401 · Reconnectez-vous"]
    A -- oui --> B{"Compte actif ?<br/>jeton CSRF valide ?"}
    B -- non --> F1["403"]
    B -- oui --> C{"Rôle autorisé<br/>pour cette route ?"}
    C -- non --> F2["403 · Action non autorisée"]
    C -- oui --> D{"Périmètre du service :<br/>filière, entreprise,<br/>affectation, année"}
    D -- hors périmètre --> F3["404 / 403"]
    D -- ok --> OK["Traitement + audit"]
```

- **Authentification par session** (cookie `HttpOnly`) avec **protection CSRF** ; mots de passe hachés avec BCrypt.
- **Contrôle par rôle** sur les routes, puis **contrôle de périmètre dans les services (RG6)** : un coordinateur ne voit que ses filières, une entreprise que ses offres et ses stagiaires, un enseignant que ses encadrés et ses jurys, un étudiant que son dossier. Cela s’applique aussi aux fichiers, exports CSV et tableaux de bord.
- **Plusieurs onglets** : un navigateur partage une seule session. Si on se connecte avec un autre compte dans un onglet, les autres onglets basculent automatiquement sur ce compte.
- **Historique d’audit** de toutes les décisions, avec motif.
- **Secrets uniquement dans l’environnement** : le fichier `.env` est généré localement et n’est jamais versionné. Seul `.env.example` (noms des variables, sans valeur) est publié.

---

## 10. Installation pas à pas

> **Lancement en une commande** (Windows, depuis la racine) : `.\docs\start-stageensa.ps1` démarre MySQL, Mailpit, l’API et l’interface. Avec `-Seed`, il recrée le jeu de démonstration ; `-Stop` arrête l’ensemble. Le [RUNBOOK](docs/RUNBOOK.md) détaille chaque étape manuelle, les options et le dépannage.

### Prérequis

| Outil | Version |
| --- | --- |
| JDK | 21.0.13 ou plus récent (sa base de fuseaux horaires gère correctement Casablanca) |
| Node.js | 22.18 ou plus récent |
| Docker Desktop | avec Docker Compose |
| Edge ou Chrome | Pour Playwright, Edge par défaut ou Chrome avec `STAGEENSA_BROWSER=chrome` |

Ports utilisés sur la machine : **3307** (MySQL), **1025** et **8025** (Mailpit), **8080** (API), **5173** (interface).

### Étapes

```mermaid
flowchart LR
    S1["1 · Cloner"] --> S2["2 · Générer .env<br/>node scripts/init-env.mjs"]
    S2 --> S3["3 · Lancer MySQL + Mailpit<br/>docker compose up -d"]
    S3 --> S4["4 · Compiler et tester<br/>./mvnw clean verify"]
    S4 --> S5["5 · Lancer l’API<br/>:8080"]
    S5 --> S6["6 · Lancer l’interface<br/>:5173"]
```

```bash
# 1. Récupérer le projet
git clone https://github.com/amine-LabsCraft/Gestion_Stage_JEE_.git
cd Gestion_Stage_JEE_

# 2. Créer le fichier .env : secrets générés localement, jamais affichés
node scripts/init-env.mjs

# 3. Démarrer MySQL 8.4 et Mailpit (bases stageensa, stageensa_test et stageensa_demo)
docker compose up -d

# 4. Compiler le backend et lancer les 73 tests (sur la base jetable stageensa_test)
cd backend
./mvnw -B -ntp clean verify          # sous PowerShell : .\mvnw.cmd -B -ntp clean verify

# 5. Lancer l’API (terminal 1) : http://127.0.0.1:8080, migrations Flyway appliquées
./mvnw -B -ntp spring-boot:run

# 6. Lancer l’interface (terminal 2) : http://127.0.0.1:5173
cd ../frontend
npm ci
npm run dev
```

Au premier démarrage, un compte coordinateur d’amorçage est créé à partir des variables `STAGEENSA_BOOTSTRAP_COORDINATOR_*` de `.env`. Les courriels envoyés par l’application s’affichent dans **Mailpit** : http://127.0.0.1:8025.

---

## 11. Lancer la démonstration

Pour utiliser aussi le bouton de l’assistant après connexion, préparer Python, Chroma, le PDF local et les deux clés NVIDIA avant le démarrage de Spring. La [procédure de l’assistant Passage](backend/rag/README.md) donne les commandes d’installation et de réindexation ainsi que les quatre routes HTTP.

La base `stageensa_demo` contient un jeu de données **entièrement fictif** : 74 comptes, 28 offres, 71 candidatures, 18 conventions, une année courante et une année archivée.

**Démarrer** (PowerShell, depuis `backend/`, après `clean verify`) :

```powershell
$env:STAGEENSA_DB_NAME='stageensa_demo'; $env:SPRING_PROFILES_ACTIVE='demo'; $env:STAGEENSA_DEMO_SEED='true'; java -jar target\stageensa-1.0.0.jar
```

`STAGEENSA_DEMO_SEED='true'` recrée la base de démonstration à chaque démarrage (environ 15 secondes). Mettre `'false'` pour conserver les modifications faites pendant la démo. Puis, dans un second terminal, `cd frontend` et `npm run dev`.

**Se connecter** sur http://127.0.0.1:5173. Tous les comptes de démonstration utilisent le mot de passe défini par `STAGEENSA_DEMO_PASSWORD` dans votre `.env`.

| Profil | Adresse | À essayer |
| --- | --- | --- |
| Étudiant (deux propositions) | `amine.aitali@etu.stageensa.example` | Dossier, catalogue, comparer et confirmer une proposition |
| Étudiant (candidatures variées) | `youssef.benali@etu.stageensa.example` | Entretien, refus motivé, profil et CV |
| Entreprise | `rh@atlas.stageensa.example` | Offres, candidatures, convention |
| Entreprise en attente de validation | `contact@nova.stageensa.example` | Inscription puis validation |
| Tuteur | `tuteur@oasis.stageensa.example` | Commentaires, évaluation du tuteur |
| Enseignante (jury) | `fatima.amrani@ens.stageensa.example` | Encadrements, jurys, saisie de note |
| Coordination | `coord.info@stageensa.example` | Validations, soutenances, pilotage, historique |

Le déroulé complet en six moments, de la publication d’une offre au PV, est dans [`docs/DEMONSTRATION.md`](docs/DEMONSTRATION.md).

> Astuce : pour tester deux comptes en même temps, ouvrez-les dans deux navigateurs différents ou une fenêtre privée.

**Arrêter** : `Ctrl+C` dans chaque terminal, puis `docker compose stop` (les données sont conservées ; ne pas ajouter `-v`, qui efface les bases).

---

## 12. Consulter la base de données

Avec un client graphique (MySQL Workbench, DBeaver, extension VS Code) :

| Paramètre | Valeur |
| --- | --- |
| Hôte | `127.0.0.1` |
| Port | **`3307`** (le port 3306 correspond à un éventuel MySQL installé sur Windows) |
| Utilisateur | `stageensa` |
| Mot de passe | valeur de `STAGEENSA_DB_PASSWORD` dans `.env` |
| Base | `stageensa_demo` (démonstration) ou `stageensa` |

Ou sans rien installer :

```powershell
docker exec -it stageensa-mysql-1 mysql -ustageensa -p stageensa_demo
```

```sql
SHOW TABLES;
SELECT id, role, full_name, email FROM account ORDER BY role, full_name;
SELECT id, title, status FROM offer;
```

---

## 13. Tests et qualité

```mermaid
flowchart LR
    U["Tests unitaires<br/>JUnit · Vitest"] --> I["Tests d’intégration<br/>sur MySQL réel"]
    I --> E["Parcours de bout en bout<br/>Playwright + axe"]
```

| Niveau | Commande | Résultat |
| --- | --- | --- |
| Backend (unitaires + intégration MySQL) | `cd backend && ./mvnw -B -ntp clean verify` | **73 tests, 0 échec** couvrant les droits, la validation, les règles métier, la concurrence, les notes, les CSV, les PDF, l’archivage et le parcours PFE. |
| Extension Passage | `python -m unittest discover -s backend/rag` et `STAGEENSA_E2E_RAG=1 npm run test:e2e -- assistant.spec.ts` dans le frontend | 9 tests Python et 4 parcours navigateur. Voir le [bilan de vérification](docs/validation/VERIFICATION-PASSAGE.md). |
| Frontend | `npm run lint && npm run typecheck && npm test && npm run build` | 0 avertissement ESLint (dont accessibilité jsx-a11y), TypeScript strict, **18 tests Vitest** |
| Bout en bout, lecture | `npx playwright test e2e/parcours.spec.ts` | **21 tests** incluant 22 combinaisons de page et de profil sur quatre largeurs, le clavier, les filtres, la reprise réseau, le périmètre du tuteur et les sessions multi-onglets. Aucun manquement détecté par axe sur les pages testées avec les règles WCAG 2.1 A et AA. |
| Bout en bout, écriture | `STAGEENSA_E2E_WRITE=1 npx playwright test e2e/ecritures.spec.ts` | **8 scénarios** incluant les deux inscriptions. Exécuter sur une base de démonstration jetable et fraîche. |
| Captures | `STAGEENSA_CAPTURES=1 npx playwright test e2e/captures.spec.ts` | **1 test** produisant 15 captures du rapport. |

Les tests de bout en bout nécessitent l’API en profil `demo`, Edge ou Chrome installé et `STAGEENSA_DEMO_PASSWORD` dans l’environnement. Les scénarios détaillés sont dans [`TESTING.md`](TESTING.md).

Principes suivis :

- Les règles de concurrence, de capacité et d’agrégation sont testées sur **MySQL**, jamais sur une base en mémoire.
- Toutes les données de test sont **synthétiques**.
- Aucun envoi de courriel réel : tout est capturé par Mailpit.

---

## 14. Organisation du dépôt

```text
.
├── backend/                     API Spring Boot (Java 21, Maven Wrapper)
│   └── src/main/java/ma/ensa/stageensa/
│       ├── accounts/            comptes, entreprises, filières, inscriptions, session
│       ├── offers/              offres et validation par filière
│       ├── applications/        candidatures, entretiens, confirmation
│       ├── agreements/          conventions, avenants, numérotation
│       ├── internships/         encadrement, rapports, évaluation du tuteur
│       ├── defenses/            jurys, planification, notes, PV
│       ├── reporting/           tableaux de bord et exports CSV
│       ├── shared/              sécurité, erreurs, PDF, audit, notifications, temps
│       └── demo/                jeu de données fictif (profil demo)
│   └── src/main/resources/db/migration/   schéma Flyway (V1, V2)
├── frontend/                    interface React + TypeScript (Vite)
│   ├── src/api/                 client HTTP commun et types
│   ├── src/features/            un dossier par espace : student, company, teacher, coordination…
│   ├── src/session/             session et synchronisation entre onglets
│   └── e2e/                     tests Playwright
├── docker/                      initialisation MySQL (bases de test et de démo)
├── docs/                        UML, traçabilité, démonstration, rapport, captures, maquettes
├── scripts/init-env.mjs         génération du fichier .env local
├── compose.yaml                 MySQL 8.4 + Mailpit
└── .env.example                 noms des variables d’environnement (sans valeur)
```

---

## 15. Documentation détaillée

| Document | Contenu |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Choix techniques comparés, concurrence, interprétations des règles |
| [DATABASE.md](DATABASE.md) | Tables, contraintes, index |
| [API.md](API.md) | Contrat de l’API REST (`/api/v1`), documentation OpenAPI servie par l’application |
| [docs/README.md](docs/README.md) | Index de la documentation et correspondance avec les livrables du PDF |
| [docs/RUNBOOK.md](docs/RUNBOOK.md) | Lancement automatique (`docs/start-stageensa.ps1`) ou manuel, tests, arrêt, dépannage |
| [docs/api/](docs/api/README.md) | Contrat OpenAPI exporté (Swagger, import Postman) |
| [docs/TRACABILITE.md](docs/TRACABILITE.md) | 36 fonctionnalités et 48 règles → code et tests |
| [docs/uml/](docs/uml/README.md) | Diagrammes D1 à D7 (sources PlantUML et rendus SVG) |
| [docs/DEMONSTRATION.md](docs/DEMONSTRATION.md) | Comptes et déroulé de la démonstration |
| [docs/RAPPORT.md](docs/RAPPORT.md) | Rapport du projet (sept chapitres) |
| [TESTING.md](TESTING.md) | Stratégie et scénarios de test |
| [TASKS.md](TASKS.md) | Plan de réalisation et journal des vérifications |
| [PRODUCT.md](PRODUCT.md), [DESIGN.md](DESIGN.md), [maquettes](docs/ui/maquettes.html) | Intention produit et système visuel |

L’énoncé officiel du projet (PDF de l’école) n’est pas publié dans ce dépôt.

---

## 16. Auteurs

Projet réalisé en binôme à l’**ENSA Khouribga** dans le cadre du module JEE :

- **Amine Ait Ali**



## Travaux locaux du lot 0

Voir [audit et décisions](docs/lot-0/AUDIT.md), [plan](docs/lot-0/PLAN.md) et [commandes de vérification](docs/lot-0/RECETTE.md). Les contrôles Java et de formatage nécessitent la référence Git origin/main et un clone avec son historique.

## Invitation et sécurité

La variable backend **STAGEENSA_MAIL_KEY** est obligatoire au démarrage. Pour une première installation, `node scripts/init-env.mjs` la génère. Pour une installation existante, configurer une clé dédiée stable de 32 octets en Base64 comme indiqué dans le [guide d'exploitation](docs/RUNBOOK.md). Le script préserve la configuration existante. Un enseignant ou un tuteur choisit son mot de passe depuis le lien reçu dans Mailpit. Validité de 72 heures pour une invitation, une heure pour un oubli. Chaque rôle dispose de la rubrique Sécurité dans Mon profil. Les comptes prédéfinis de démonstration conservent le mot de passe de démo. Voir aussi les [contrats](API.md).
