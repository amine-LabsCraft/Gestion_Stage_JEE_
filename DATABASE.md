# Base de données — StageENSA

MySQL 8.4 LTS, moteur InnoDB et schéma versionné par Flyway. Les identifiants techniques sont `BIGINT AUTO_INCREMENT`. Les états sont des `VARCHAR` à collation `ascii_bin` avec `CHECK` et des énumérations Java sérialisées par nom. Utiliser `DATETIME(6)` normalisé en UTC pour les événements et créneaux, `DATE` pour les dates civiles et `DECIMAL` pour montant, pondération et note. Utiliser `utf8mb4` pour les textes. Configurer explicitement l’isolation `READ COMMITTED` et le fuseau UTC côté connexion. Le calendrier civil utilise `Africa/Casablanca`. Le schéma compte **40 tables**.

| Migration | Contenu |
| --- | --- |
| `V1__schema.sql` | 38 tables, contraintes et index |
| `V2__reference_data.sql` | Données de référence : filières, année, salles, critères, paramètres |
| `V3__account_tokens.sql` | Table `account_token`, version des mots de passe, courriels chiffrés |
| `V4__account_profile.sql` | Table `account_profile` (photo, CIN, téléphone, adresse universitaire) et code Apogée de l’étudiant |

Une migration appliquée n’est jamais modifiée. Toute évolution doit conserver les invariants et mettre à jour D2, D6 et les migrations.

## Relations et contraintes

| Tables | Clés et invariants |
| --- | --- |
| `account`, `account_profile`, `account_token`, `student`, `teacher`, `company`, `company_member`, `coordinator_program` | Normaliser l’e-mail dans un seul service, puis appliquer `UNIQUE(email_normalized)` avec `utf8mb4_0900_bin` sur la valeur canonique. Contrôler le rôle par `CHECK`. Statut d’activation séparé du statut de validation entreprise. Profils en composition et `student.number` unique. Plusieurs comptes entreprise peuvent être rattachés à une organisation. Accès des tuteurs limité aux dossiers assignés. |
| `program`, `academic_year`, `enrollment`, `room` | Années et filières stables. `enrollment(student_id, year_id)` unique avec filière, année d’étude, indicateur dernière année dérivé de la filière. Les dossiers historiques référencent une inscription précise. Salle avec code unique et état d’activation. |
| `offer`, `offer_program`, `offer_skill`, `offer_review` | FK entreprise et année. Une filière minimale à la soumission. `offer_program` et `offer_skill` matérialisent les associations. Une décision par filière et tour, avec auteur, date et motif. `check(places > 0)` et cohérence structurelle des dates. La durée et les dates limites liées à `Clock` se contrôlent dans le service. |
| `application`, `interview`, `document`, `document_content` | `UNIQUE(student_id, offer_id)` permanent. Les trois clés étudiant, année et type sont `NOT NULL`. La colonne générée `confirmed_guard` vaut `1` si l’état est `CONFIRMEE` et `NULL` sinon. `UNIQUE(student_id, year_id, offer_type, confirmed_guard)` laisse coexister les dossiers non confirmés et protège RG23. Année et type figés par FK composite vers une clé unique de l’offre. Échéance persistée à l’acceptation. Stocker les pièces en `LONGBLOB` avec métadonnées distinctes. [Colonnes générées](https://dev.mysql.com/doc/refman/8.4/en/create-table-generated-columns.html) · [Index uniques](https://dev.mysql.com/doc/refman/8.4/en/create-index.html) |
| `agreement`, `agreement_amendment`, `agreement_number` | `UNIQUE(application_id)`, `UNIQUE(reference)`, montant strictement positif si renseigné. Initialiser ou incrémenter le compteur du millésime par `INSERT … ON DUPLICATE KEY UPDATE sequence_value = sequence_value + 1`, lire sa valeur dans la même transaction, puis réserver la référence. Figer les champs PDF et leurs versions, joindre document généré et copie signée. Un avenant numéroté conserve son état et son historique. |
| `supervision`, `progress_report`, `report_comment`, `criterion`, `tutor_evaluation`, `criterion_score` | Une affectation courante par stage, historique lors d’une réaffectation. Verrou enseignant et décompte des étudiants distincts pour RG32. Commentaires sans suppression, FK auteur, horodatage. Une évaluation par stage, scores uniques par critère, plage de paramétrage contrôlée et grille figée. |
| `defense`, `jury_member`, `room_booking`, `teacher_booking`, `jury_grade`, `minutes`, `grade_amendment` | Une soutenance par convention, jury et note uniques par enseignant. La note référence l’appartenance au jury. Trois jurés avec encadrant validés en service. Versions du PV numérotées, contenu et résultats figés. Une demande motivée et une décision de correction sont liées aux versions. Le verrouillage des ressources sérialise le contrôle de leurs créneaux. |
| `rule_parameter`, `notification`, `mail_outbox`, `audit_event` | Paramètres identifiés par clé, année, portée et version, contrôle de type et de cohérence en service. Audit append-only, horloge et acteur humain ou système, identité métier, portée et motif. Notification unique par événement et destinataire, contrôles de propriété sur consultation et lecture. Mail avec réessais bornés et suivi des échecs. |

Les relations vers dossiers historiques utilisent `ON DELETE RESTRICT`. Une invalidation métier s’exprime dans l’état et l’audit. Les vérifications de cohérence entre plusieurs lignes sont réalisées dans le service, sous les verrous documentés dans [Architecture](ARCHITECTURE.md).

## Créneaux

Chaque réservation porte `defense_id`, l’ID de la ressource, `starts_at` et `ends_at` en UTC, en `DATETIME(6) NOT NULL`. Un `CHECK (ends_at > starts_at)` protège les bornes. Indexer `(room_id, starts_at, ends_at)` et `(teacher_id, starts_at, ends_at)` pour la recherche. Prévoir une réservation de salle par soutenance et une ligne par membre du jury. Au terme des verrous de salle puis d’enseignant décrits dans [Architecture](ARCHITECTURE.md), vérifier `starts_at < :requestedEnd AND ends_at > :requestedStart`, en excluant le dossier en cours si les réservations sont remplacées. Le prédicat accepte le départ à 10 h 45 lorsqu’un autre créneau finit à 10 h 45. Les trois réservations enseignant et la réservation salle sont écrites ou annulées ensemble. Réserver l’écriture de ces tables à l’application, afin que les traitements passent tous par le protocole de verrouillage. [Isolation InnoDB](https://dev.mysql.com/doc/refman/8.4/en/innodb-transaction-isolation-levels.html)

## Paramètres et projections

Initialiser les paramètres avec les valeurs du PDF. Inclure durées par type `1–2`, `2–3`, `4–6` mois, plafond de candidatures `5`, confirmation `7` jours, rappel de signature `7` jours, charge `8`, cadence et tolérance de dépôt `15` jours, jury `3`, durée `45` minutes, PDF final `20` Mo, barème sur `20`, pondérations `60/40` et seuils `10/12/14/16`. Les modifications contrôlent entiers, plages, ordre des seuils et somme des pondérations. L’énoncé fixe les valeurs initiales. Voir la politique de versionnement dans l’architecture.

Calcul SQL du taux de placement via inscriptions de l’année sélectionnée et existence d’au moins une convention signée, groupées par filière. Compter les étudiants distincts pour accepter plusieurs stages signés par étudiant. Utiliser des agrégats SQL par ville et secteur en déclarant l’unité comptée dans l’interface, par exemple offres publiées. Une filière sans étudiants affiche une valeur manquante et le dénominateur zéro. Listes paginées par année/statut/ID, index sur les FK de recherche et les dates des jobs. Inspecter `EXPLAIN ANALYZE` sur données synthétiques étendues avant d’ajouter des index supplémentaires.

## Données et exploitation

Activer le jeu fictif via un profil de démonstration explicite. Minimum 30 étudiants, 10 entreprises, 25 offres et 60 candidatures, avec distributions d’états plausibles, pièces PDF fictives et créneaux de démonstration. Générer les dates par rapport à une horloge de démo documentée. Ajouter au moins un dossier signé, un dossier en attente, un PFE prêt pour la soutenance, une année archivée et un projet sans soutenance. Déclencher les e-mails de démo sur SMTP local. Le script de chargement doit être relançable. Tester sauvegarde et restauration sans écraser une base existante.

## Migration V3 · accès au compte

La migration est additive : V1 et V2 ne changent pas, et les comptes antérieurs gardent leur mot de passe.

| Élément | Rôle |
| --- | --- |
| `account.credentials_version`, `account.password_changed_at` | Version du mot de passe, utilisée pour fermer les anciennes sessions, et date du dernier changement |
| `account_token` | Liens d’invitation et de réinitialisation. Seule l’empreinte SHA-256 du jeton est stockée, avec une contrainte d’unicité. Index par compte et usage, et par expiration |
| `mail_outbox.sensitive`, `mail_outbox.account_token_id` | Courriel chiffré lié à un seul jeton. `notification_id` n’est nul que dans ce cas, garanti par `CHECK` |

- **Ordre des verrous** : compte, puis jetons, puis file de courriels.
- **Créateur d’origine** : la première ligne `INVITATION` d’un compte identifie qui l’a invité, même si le lien a expiré. Ne pas la purger tant que l’invitation est en attente : le droit de renvoi en dépend.
- **Corps chiffré** : AES-GCM, authentifié avec l’identifiant du jeton et le destinataire. Il est effacé après l’envoi, la révocation ou l’expiration.
- `sensitive` est un mot réservé de MySQL 8.4 : l’entourer d’accents graves dans le SQL.

## Migration V4 · profil personnel

La migration est additive : aucune colonne n’est modifiée ni supprimée.

| Élément | Rôle |
| --- | --- |
| `account_profile` | Une ligne au plus par compte : téléphone, adresse universitaire, CIN, photo et sa version. Supprimée avec le compte |
| `student.apogee_code` | Code Apogée, réservé à l’étudiant, unique, 6 à 10 chiffres (`CHECK`) |
| `ck_profile_cin` | Une ou deux lettres puis 4 à 7 chiffres |

- Les téléphones déjà saisis par les étudiants sont recopiés dans `account_profile`. La colonne `student.phone` reste en place mais n’est plus lue.
- Seul le titulaire lit et modifie ces données (`ProfileService`). Seul le code Apogée est unique en base ; le CIN et l’adresse universitaire ne le sont pas.
- La photo est décodée, recadrée puis réencodée en JPEG avant l’enregistrement. Les métadonnées du fichier d’origine sont perdues.
