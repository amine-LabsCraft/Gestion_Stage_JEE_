# Démonstration de StageENSA

Ce guide sert à répéter et à dérouler la démonstration. Il donne la préparation, les comptes, les six moments et l’historique des recettes.

| Étape | Où |
| --- | --- |
| Lancer et vérifier les accès | [Préparer la base](#préparer-la-base-de-démonstration) |
| Choisir un compte | [Comptes](#comptes-de-démonstration) |
| Jouer la démonstration | [Déroulé en six moments](#déroulé) |
| Dernières vérifications | [Le jour de la soutenance](#le-jour-de-la-soutenance) |

## Préparer la base de démonstration

**En privé**, lancer `.\docs\start-stageensa.ps1` depuis la racine. La fenêtre indique les adresses et affiche « Pour commencer » avec un accès vérifié par type, puis la liste des comptes fictifs et leurs contextes. Le jeu initial contient 2 comptes de coordination, 8 enseignants, 12 responsables d’entreprise, 10 tuteurs et 42 étudiants. Le navigateur ouvre http://127.0.0.1:5173.

Vérifier les cinq mentions « connexion vérifiée ». Chacune confirme une connexion suivie d’une déconnexion. Les autres comptes sont présentés à partir de l’annuaire local. Si un groupe affiche un échec, contrôler l’environnement utilisé au lancement avant toute remise à zéro. Voir les [sorties masquées de la recette](validation/LANCEUR.md).

Utiliser `.\docs\start-stageensa.ps1 -Accounts` dans un terminal privé pour revoir les accès. Pour une projection, utiliser un nouveau terminal avec `.\docs\start-stageensa.ps1 -HideAccounts`. Cette option ne retire pas le contenu déjà affiché dans une autre fenêtre. La liste est un instantané du démarrage. Un mot de passe modifié reste personnel.

La relance ordinaire conserve les essais. **`-Seed` efface le contenu de la base de démo.** Pour repartir volontairement à neuf, utiliser `-Stop` puis `.\docs\start-stageensa.ps1 -Seed`. Le [guide de lancement](RUNBOOK.md) détaille les options, le dépannage, le lancement manuel et le [partage par VS Code](RUNBOOK.md#35-tout-lancer-en-une-seule-commande-et-partager-le-port-avec-vs-code).

### Comment le jeu est construit

Le seed (`backend/src/main/java/ma/ensa/stageensa/demo/DemoSeeder.java`, profil `demo`) recrée entièrement la base `stageensa_demo` puis rejoue un historique fictif **au travers des services métier** : chaque transition passe par les mêmes règles, notifications et journaux que l’application. Il refuse de s’exécuter sur une base dont le nom ne se termine pas par `_demo`. Il est relançable : chaque lancement repart d’une base vide.

- Les dates sont relatives au jour du seed. Pendant le seed, une **horloge de démonstration** (`DemoClock`) est fixée sur les instants simulés de l’historique, jamais au-delà de l’heure réelle ; elle revient ensuite à l’heure système. Aucune date système n’est modifiée. Les tâches planifiées sont suspendues pendant le seed.
- Les courriels de l’historique simulé ne partent pas : seuls ceux déclenchés pendant la démonstration arrivent dans Mailpit. Les notifications internes de plus de trois jours sont marquées lues.
- Toutes les personnes, entreprises, adresses (domaine réservé `stageensa.example`) et PDF sont fictifs.

Le mot de passe commun des comptes fictifs est lu dans `STAGEENSA_DEMO_PASSWORD` (8 caractères au moins), généré dans `.env` par `scripts/init-env.mjs` ; il n’est écrit dans aucun fichier versionné. Le journal du backend se termine par une ligne du type `Démo : base stageensa_demo recréée en 18177 ms (74 comptes, 28 offres, 71 candidatures, 18 conventions).` Le [lancement manuel](RUNBOOK.md#33-api-spring-boot-terminal-1) donne les commandes sans le script.

## Contenu du jeu (constaté le 2026-12-09)

| Élément | Volume | Détail |
| --- | --- | --- |
| Étudiants | 42 | 36 inscrits en 2026-2027 (IID, GI, GE, RST, niveaux 3 à 5) et 6 diplômés de 2025-2026 |
| Entreprises | 12 | 10 validées avec un responsable et un tuteur, **Nova Mobilités** en attente, Sahara Conseil Express refusée avec motif |
| Enseignants / coordinateurs | 8 / 2 | Coordination Informatique (IID, GI) et Génie (GE, GPEE, RST) |
| Offres | 28 | 15 publiées, 6 clôturées, 2 brouillons, 1 en validation, 1 refusée avec motif (2026-2027) ; 3 en 2025-2026 |
| Candidatures | 71 | Soumises, en examen, entretiens planifiés, acceptées, confirmées, refusées avec motif, retirées |
| Conventions | 18 | Brouillon, à valider (2), refusée à corriger, validée à signer, signées ; 6 en 2025-2026 |
| Soutenances | 10 | 6 PV validés en 2025-2026 (année **archivée**), 1 PV validé avec rectification demandée, 1 soutenance tenue hier sans note, 1 jury à planifier, 1 soutenance dans trois jours |

## Comptes de démonstration

| Profil | Adresse | Usage |
| --- | --- | --- |
| Coordination Informatique | `coord.info@stageensa.example` | Validations, soutenances IID/GI, pilotage, archive |
| Coordination Génie | `coord.genie@stageensa.example` | Filières GE, GPEE, RST (isolement RG6) |
| Étudiant Amine Ait Ali, deux propositions | `amine.aitali@etu.stageensa.example` | Moments 2 et 3 |
| Étudiant, candidatures variées | `youssef.benali@etu.stageensa.example` | Catalogue, entretien, refus motivé |
| Entreprise en attente | `contact@nova.stageensa.example` | Moment 1 |
| Responsable d’entreprise | `rh@atlas.stageensa.example`, `rh@medina.stageensa.example`, `rh@phosphore.stageensa.example` | Moments 1 à 3 |
| Tuteur | `tuteur@oasis.stageensa.example`, `tuteur@medina.stageensa.example` | Commentaires et évaluation |
| Jury de Hicham | `fatima.amrani@ens.stageensa.example` (encadrante), `mehdi.bennani@ens.stageensa.example` (président), `leila.chraibi@ens.stageensa.example` | Moment 5 |
| Encadrant en cours | `omar.rami@ens.stageensa.example`, `khadija.idrissi@ens.stageensa.example` | Rapports à commenter |

## Déroulé

| Moment | Acteur et manipulation | Résultat visible |
| --- | --- | --- |
| 1 · Publier une offre | **Nova Mobilités** se connecte : compte en attente, son brouillon « Modélisation de la demande de covoiturage » ne peut pas être soumis. La coordination Informatique valide l’entreprise (Validations). Nova soumet, la coordination valide. Montrer aussi l’offre « Assistant de planification des tournées » de Medina, refusée avec motif, à corriger puis resoumettre. | Publication bloquée jusqu’à validation de l’entreprise. L’offre validée apparaît au catalogue et le motif du refus reste dans l’historique. |
| 2 · Choisir un stage | **Amine Ait Ali** (IID, 5e année) ouvre son dossier : « 1 candidature active sur 5 autorisées » (RG17) et, séparément, « 2 propositions à confirmer » avec leurs échéances ; « Comparer mes propositions ». Il filtre le catalogue (compétence Python, filtres retirables), puis confirme « Pipeline de données industrielles ». | La boîte de dialogue liste l’acceptation annulée. Une seule convention brouillon est créée, l’autre place est libérée. Notifications chez l’étudiant et les entreprises. |
| 3 · Signer et suivre | **rh@atlas** complète la convention (tuteur Driss Benkirane, missions, gratification) et la soumet. La coordination la valide puis affecte un encadrant. Le PDF signé est déposé. Pour le suivi, ouvrir le dossier de **Nour Zahraoui** (Oasis Énergie) : rapports et commentaires de l’encadrant et du tuteur. | PDF numéroté `CONV-2026-xxxx`, suivi débloqué après signature, commentaires des deux encadrants. |
| 4 · Planifier | Coordination → Soutenances : compteurs « Prêtes à planifier » (1), « Prérequis manquants » (3, rapports finaux attendus) et « Planifiées » (3), filtre « Prêtes à planifier » → **Aya Bennis** (PFE terminé, rapport final et évaluation tuteur visibles, jury Rami, El Fassi, Lahlou). Choisir le créneau de la soutenance d’**Omar Tahiri** (dans trois jours, salle A101), puis le créneau adjacent. | Conflit explicité (salle A101 et Pr. El Fassi déjà réservés). Le créneau adjacent est accepté ; le jury et l’étudiant sont notifiés. |
| 5 · Évaluer | Soutenance de **Hicham Mansouri** (tenue hier) : les trois jurés saisissent 14, 16 et 18 ; l’évaluation du tuteur vaut 15. La coordination valide le PV. Montrer ensuite la soutenance de **Lina Karim** et sa demande de rectification motivée. | Note 15,60, mention Bien, PDF du PV, notes verrouillées. Demande de rectification à approuver ou refuser. |
| 6 · Piloter et tracer | Coordination : Pilotage avec l’année 2026-2027 (dossiers à traiter en tête, boutons « Examiner ») puis 2025-2026 (archivée), filtre filière, trois exports CSV, Historique. | 12 offres publiées et le même total dans les répartitions par secteur et par ville, taux de placement sur inscrits et conventions signées, charge des encadrants, exports, année archivée en lecture seule (modification refusée `YEAR_ARCHIVED`). |

Mailpit (`http://127.0.0.1:8025`) montre les courriels des actions de la démonstration.

## Moment facultatif · Invitation et mot de passe

1. La coordination Informatique ouvre **Comptes** et crée un enseignant avec une adresse en `@ens.stageensa.example`. Aucun mot de passe n’est demandé.
2. Ouvrir Mailpit et suivre le lien reçu. La page affiche l’adresse masquée et demande un mot de passe robuste.
3. L’enseignant se connecte avec ce mot de passe. **Mon profil › Sécurité** permet de le changer.
4. Rouvrir le même lien : il est refusé, car il ne sert qu’une fois.

Ce parcours est rejoué par `ecritures.spec.ts`. Il crée un compte dans la base de démonstration.

## Moment facultatif · Assistant Passage

L’assistant ne relève d’aucune exigence F ou RG. Si ses prérequis sont prêts (voir [backend/rag/README.md](../backend/rag/README.md)), le bouton de l’assistant, après connexion, permet d’interroger l’énoncé et les guides avec citation des sources. Il donne aussi les compteurs du compte connecté, dans le respect de ses droits. Sans ces prérequis, il répond qu’il est indisponible ; le reste de la démonstration n’en dépend pas.

## Le jour de la soutenance

- Relancer le seed le matin même avec `-Stop` puis `-Seed` : les échéances (confirmation sous 7 jours, soutenance dans trois jours) sont calculées depuis le jour du seed.
- Vérifier la connexion des quatre profils, l’ouverture d’un PDF et l’arrivée d’un courriel dans Mailpit.
- Projeter avec `-HideAccounts`, dans un terminal neuf.
- Garder une capture par phase en secours : un refus contrôlé, un chevauchement, deux PDF, une notification et son courriel.
- Si une fonctionnalité est indisponible, le dire et indiquer son impact. Ne pas montrer une maquette comme preuve d’exécution.
## Historique des recettes

### 2026-12-12, finalisation

- Le jar réel a été lancé en profil `demo` sur une base jetable. Seed en 18,1 s, puis volumes mesurés en SQL : 42 étudiants, 12 entreprises dont 10 validées, 28 offres et 71 candidatures.
- Playwright a réussi 30 tests : 21 de parcours, 8 d’écriture et 1 de captures (15 images). Un redémarrage sans seed conserve toutes les données.
- Une convention et un PV ont été téléchargés et ouverts. Mailpit a reçu les messages, tous adressés à des domaines fictifs. Le détail figure dans [validation/RECETTE-2026-12-12.md](validation/RECETTE-2026-12-12.md).
- La campagne qui intègre l’assistant Passage est décrite dans [validation/VERIFICATION-PASSAGE.md](validation/VERIFICATION-PASSAGE.md).
- Le script [start-stageensa.ps1](start-stageensa.ps1) a été testé de bout en bout sur une base jetable : seed et démarrage en 33 s, interface et API à 200, puis arrêt propre.

### 2026-12-10, après corrections

- Base isolée `stageensa_ui_demo` recréée par le seed (74 comptes, 28 offres, 71 candidatures, 18 conventions), backend sur :8081 lancé depuis les classes compilées, Vite sur :5174 : `npx playwright test captures` (captures du rapport régénérées), puis `ecritures` 6 verts et `parcours` 13 verts. Le dossier d’Amine Ait Ali affiche 1 candidature active sur 5 et 2 propositions ; l’export « Étudiants sans stage » donne 1 candidature active ; après confirmation et validation, la convention `CONV-2026-0009` (PDF) porte « Amine Ait Ali ». Base supprimée ensuite.

### 2026-12-09, première recette

- Seed exécuté quatre fois de suite sur `stageensa_demo` : 74 comptes, 28 offres, 71 candidatures, 18 conventions à chaque fois (16 à 18 s).
- Moments 2 à 6 rejoués dans le navigateur intégré (Vite + backend démo) : confirmation d’Amine avec annulation de la seconde proposition, convention Atlas complétée (refus RG25 sans montant puis succès), validée `CONV-2026-0009`, encadrant affecté, PDF 200 `application/pdf` ; conflit salle et juré expliqué puis créneau adjacent accepté ; notes 14/16/18, note finale 15,60 Bien, PV validé et PDF téléchargé ; trois exports CSV ; écriture sur l’année archivée refusée 409 `YEAR_ARCHIVED` ; courriels correspondants reçus dans Mailpit.
- `npx playwright test` (Edge) : 11 tests verts, dont l’audit axe WCAG 2.1 AA sans violation sur 22 écrans des quatre profils, l’absence de défilement horizontal à 375 px, le clavier, le conflit et le refus d’accès d’une entreprise à l’espace coordination.
- `STAGEENSA_E2E_WRITE=1 npx playwright test ecritures` sur une base fraîche : 6 verts, dont le moment 1 complet et le dépôt de la convention signée. Ces parcours modifient le jeu : relancer le seed ensuite.

## Point d’environnement : fuseau de Casablanca

Windows et Edge appliquent UTC+00 à Africa/Casablanca en décembre 2026. Le JDK 21.0.8 (tzdata 2025b) appliquait UTC+01, si bien qu’un créneau simulé à 10 h s’affichait à 9 h. Le JDK 21.0.13.1 (tzdata 2026f) applique UTC+00 : le poste de recette l’utilise depuis le 10 décembre 2026, et l’écran Soutenances affiche « 10 h – 10 h 45 » pour ces créneaux. Utiliser un JDK 21.0.13 ou plus récent, et vérifier `java.time.ZoneId.of("Africa/Casablanca")` à la date de la démonstration.
