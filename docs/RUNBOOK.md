# RUNBOOK — Lancer et exploiter StageENSA en local

Ce guide couvre le lancement, automatique ou manuel, le partage, les tests, l'arrêt et le dépannage de StageENSA : MySQL 8.4, Mailpit, l'API Spring Boot, l'interface React et l'assistant optionnel.

| Je veux… | Aller à |
| --- | --- |
| Lancer la démonstration et voir les comptes | `.\docs\start-stageensa.ps1`, [§ 2](#2-lancement-automatique-script) |
| Partager l'application avec quelqu'un, sans la déployer | [§ 3.5](#35-tout-lancer-en-une-seule-commande-et-partager-le-port-avec-vs-code) |
| Comprendre ou lancer chaque étape à la main | [§ 3](#3-lancement-manuel-pas-à-pas) |
| Lancer les tests | [§ 5](#5-tests) |
| Tout arrêter sans perdre mes données | `.\docs\start-stageensa.ps1 -Stop`, [§ 6](#6-arrêt) |
| Résoudre une erreur | [§ 8](#8-dépannage) |
| Ajouter la clé des courriels à un ancien `.env` | [§ 10](#10-clé-des-courriels-et-invitations) |

Toutes les commandes se lancent depuis la **racine du projet** (le dossier qui contient `compose.yaml`), dans PowerShell sous Windows.

La configuration locale reste hors de Git. En mode démo uniquement, le lanceur affiche le mot de passe commun dans le terminal. Utiliser `-HideAccounts` pour une projection, une capture ou une session enregistrée. Éviter les transcriptions et redirections de sortie en mode normal.

## 1. Prérequis

| Outil | Version | Vérification |
| --- | --- | --- |
| JDK | 21.0.13 ou plus récent (base de fuseaux 2026f, voir § 8) | `java -version` |
| Node.js et npm | Node 22.12 ou plus récent, npm 10 | `node --version` |
| Docker Desktop | moteur démarré (MySQL `mysql:8.4` et Mailpit) | `docker info` |
| Navigateur | Edge, ou Chrome avec `STAGEENSA_BROWSER=chrome`, pour Playwright | — |
| Python (optionnel) | 3.12, uniquement pour l'assistant Passage | `python --version` |

Ports utilisés par défaut :

| Port | Service | Variable qui le règle |
| --- | --- | --- |
| 3307 | MySQL | `STAGEENSA_MYSQL_PUBLISHED_PORT` |
| 1025 | SMTP Mailpit | `STAGEENSA_SMTP_PORT` |
| 8025 | Interface Mailpit | `STAGEENSA_MAILPIT_UI_PORT` |
| 8080 | API | `STAGEENSA_HTTP_PORT` |
| 5173 | Vite (développement) | — |
| 4173 | Interface compilée, à partager (§ 3.5) | — |

## 2. Lancement automatique (script)

Le script [`docs/start-stageensa.ps1`](start-stageensa.ps1) enchaîne les étapes suivantes :

1. Vérifier Java, Node et les ports. Créer `.env` s'il manque.
2. Lancer `docker compose up -d --wait`.
3. Créer la base de démonstration si besoin.
4. Reconstruire le JAR s'il manque, s'il est incomplet ou si le POM ou une source de `backend/src/main` est plus récent. Relancer `npm ci` si Vite ou le verrou installé manque ou si `package-lock.json` est plus récent.
5. Démarrer l'API et Vite en arrière-plan sur la boucle locale.
6. Attendre la disponibilité HTTP et, en démo, le nouvel annuaire atomique écrit après l'initialisation, y compris avec `-NoSeed`.
7. Vérifier les cinq connexions et déconnexions, afficher les accès sauf demande de masquage, puis ouvrir le navigateur.

Les journaux et les PID vont dans `.run/`, ignoré par Git. Une seconde exécution reconnaît l'instance du même dossier par ses processus, leurs dates de lancement, leurs commandes, les ports et les réponses HTTP. Une autre application sur le port reste intacte. Pour changer de profil, reconstruire ou recréer la base, arrêter d'abord l'instance avec `-Stop`.

Pour une démonstration privée, lancer la commande suivante. L’initialisation automatique exige un schéma Compose sans aucune table. Le [rapport du lanceur](validation/LANCEUR.md) donne les résultats attendus, dont cinq confirmations de connexion et le contrôle du mode projection.

```powershell
.\docs\start-stageensa.ps1
```

**Attention, la commande suivante recrée la base de démonstration et efface les essais.** La réserver à une remise à zéro volontaire.

```powershell
.\docs\start-stageensa.ps1 -Seed
```

Base de travail `stageensa`, sans jeu de démonstration :

```powershell
.\docs\start-stageensa.ps1 -Mode dev
```

État des services :

```powershell
.\docs\start-stageensa.ps1 -Status
```

Arrêt du frontend, du backend et des conteneurs (les volumes et les données sont conservés) :

```powershell
.\docs\start-stageensa.ps1 -Stop
```

Sans PowerShell ouvert, un double-clic sur `docs\start-stageensa.cmd` ou `docs\stop-stageensa.cmd` fait la même chose. Ces deux fichiers lancent PowerShell avec `-ExecutionPolicy Bypass` pour ce seul processus, sans changer la politique de la machine.

| Option | Effet |
| --- | --- |
| `-Mode demo` (défaut) ou `dev` | Profil `demo` sur `stageensa_demo`, ou base de travail définie dans `.env` |
| `-Seed` / `-NoSeed` | Forcer ou interdire la création du jeu. Sans option, seule une première installation Compose sur un schéma sans table est initialisée. Une erreur SQL ou de connexion ne relance jamais le seed. |
| `-Build` | Forcer la construction du JAR avant démarrage. La recette Maven complète reste indépendante du lancement. |
| `-Accounts` | Réafficher les accès de l'instance locale de démonstration avec cinq nouvelles vérifications. Aucun service ne redémarre. |
| `-HideAccounts` | Démarrer ou reprendre la démo sans afficher les identités et sans effectuer les connexions de présentation. |
| `-ApiPort 8081 -WebPort 5174` | Changer les ports de l'API et de Vite |
| `-NoDocker` | Utiliser un MySQL déjà démarré (variables `STAGEENSA_DB_*` de l'environnement ou de `.env`) |
| `-DemoDatabase nom_demo` | Autre base de démonstration. Le nom doit finir par `_demo`. |
| `-NoBrowser` | Ne pas ouvrir le navigateur |
| `-Stop -KeepDocker` | Arrêter l'API et Vite en laissant MySQL et Mailpit actifs |

Après le lancement :

| Service | Adresse |
| --- | --- |
| Application | http://127.0.0.1:5173 |
| API, santé | http://127.0.0.1:8080/actuator/health |
| Swagger UI | http://127.0.0.1:8080/api/v1/docs (publique ; « Try it out » sur une route protégée demande une session, voir § 8) |
| Contrat OpenAPI (JSON) | http://127.0.0.1:8080/api/v1/openapi (copie versionnée : [api/openapi.json](api/openapi.json)) |
| Mailpit | http://127.0.0.1:8025 |
| Journaux | `.run\backend.log`, `.run\frontend.log` |

## 3. Lancement manuel, pas à pas

### 3.1 Configuration (une seule fois)

```powershell
node scripts/init-env.mjs
```

Le script crée `.env` à partir de [`.env.example`](../.env.example), avec des mots de passe aléatoires qu'il n'affiche pas. Il ne remplace jamais un `.env` existant. Spring Boot lit ce fichier tout seul (`spring.config.import` vers `.env` et `../.env`), tout comme Docker Compose.

### 3.2 MySQL 8.4 et Mailpit

```powershell
docker compose up -d --wait
```
```powershell
docker compose ps
```

Au premier démarrage d'un volume neuf, [`docker/mysql-init/01-test-database.sh`](../docker/mysql-init/01-test-database.sh) crée les bases `stageensa_test` et `stageensa_demo`. Sur un volume plus ancien, créer la base de démonstration une fois. Les identifiants restent dans le conteneur :

```powershell
docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE IF NOT EXISTS stageensa_demo CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT ALL PRIVILEGES ON stageensa_demo.* TO \"$MYSQL_USER\"@\"%\";"'
```

Avec un MySQL 8.4 installé localement plutôt que Docker : régler `STAGEENSA_DB_HOST`, `STAGEENSA_DB_PORT` (souvent 3306), `STAGEENSA_DB_USER` et `STAGEENSA_DB_PASSWORD` dans `.env`. Utiliser un compte dédié qui n'a de droits que sur les bases StageENSA. Le serveur doit être en `READ-COMMITTED`, `utf8mb4` et UTC.

### 3.3 API Spring Boot (terminal 1)

Mode développement, sur la base `stageensa` :

```powershell
cd backend; .\mvnw.cmd -B -ntp spring-boot:run
```

Les migrations Flyway V1 à V4 s'appliquent au premier démarrage. Si aucun coordinateur n'existe, un compte d'amorçage est créé à partir des variables `STAGEENSA_BOOTSTRAP_COORDINATOR_*`.

Mode démonstration avec le jar, comme le jour de la soutenance :

```powershell
cd backend; .\mvnw.cmd -B -ntp package -DskipTests
```
```powershell
$env:SPRING_PROFILES_ACTIVE='demo'; $env:STAGEENSA_DB_NAME='stageensa_demo'; $env:STAGEENSA_DEMO_SEED='true'; java -jar target\stageensa-1.0.0.jar
```

- `STAGEENSA_DEMO_SEED='true'` recrée la base `stageensa_demo` (environ 15 à 20 s). La ligne `Démo : base stageensa_demo recréée en … ms (74 comptes, 28 offres, 71 candidatures, 18 conventions)` apparaît dans le journal.
- Pour conserver les modifications faites pendant la démonstration, relancer avec `'false'`.
- Ces variables restent posées dans le terminal jusqu'à sa fermeture.
- L'API refuse de démarrer sans `STAGEENSA_MAIL_KEY`. Un `.env` ancien peut ne pas contenir cette clé : ajouter la clé (§ 10), ou utiliser la commande du § 3.5, qui passe par le lanceur et sa clé de secours.

### 3.4 Interface React (terminal 2)

Ne pas lancer `npm ci` pendant que l'application tourne. Windows bloque les fichiers utilisés et `node_modules` reste incomplet. Faire d'abord `.\docs\start-stageensa.ps1 -Stop -KeepDocker`.

```powershell
cd frontend; npm ci; npm run dev
```

Vite sert http://127.0.0.1:5173 et relaie `/api` vers `STAGEENSA_API`, ou `http://127.0.0.1:8080` par défaut. Le port 5173 est imposé (`strictPort`). Pour un autre port : `npm run dev -- --port 5174`.

Build de production servi localement :

```powershell
cd frontend; npm run build; npm run preview
```

Le build est servi sur http://127.0.0.1:4173, avec le même proxy.

### 3.5 Tout lancer en une seule commande et partager le port avec VS Code

Cette commande remplace les terminaux 1 et 2. La lancer depuis la racine du projet, dans le terminal de VS Code :

```powershell
$env:__VITE_ADDITIONAL_SERVER_ALLOWED_HOSTS='.devtunnels.ms'; .\docs\start-stageensa.ps1 -Stop -KeepDocker; .\docs\start-stageensa.ps1 -NoBrowser -HideAccounts; if ($?) { npm --prefix frontend run build; if ($?) { .\docs\start-stageensa.ps1 -Accounts; npm --prefix frontend run preview } }
```

Elle enchaîne les étapes suivantes :

1. Arrêter l'ancienne instance, sans effacer les données.
2. Démarrer MySQL, Mailpit et l'API en mode démo. Le JAR et `node_modules` sont reconstruits si besoin.
3. Compiler l'interface.
4. Afficher tous les comptes fictifs par type, avec leur adresse et leur mot de passe, puis servir l'interface sur http://127.0.0.1:4173. Le terminal reste occupé : le laisser ouvert pendant le partage.

Partager ensuite l'application :

1. Dans VS Code, ouvrir l'onglet **Ports** (à côté de Terminal), puis **Transférer un port** (*Forward a Port*).
2. Saisir `4173` et se connecter à GitHub ou Microsoft si VS Code le demande.
3. Clic droit sur la ligne, **Visibilité du port** (*Port Visibility*), puis **Public**. En mode privé, seul votre propre compte peut ouvrir le lien.
4. Copier l'adresse en `https://…-4173.….devtunnels.ms` et l'envoyer. Une page d'avertissement peut s'afficher à la première visite : choisir de continuer.

À savoir :

- Partager **uniquement le port 4173**. Il donne déjà accès à l'API. Ne pas transférer 5173 (serveur de développement, qui expose les sources), 8080, 3307 ni 8025.
- En mode public, toute personne qui a le lien atteint la page de connexion. Ne donner que le compte utile, et remettre le port en privé ou arrêter le transfert après la démonstration.
- L'ordinateur doit rester allumé et connecté. L'adresse ne fonctionne plus quand VS Code est fermé.
- Les liens contenus dans les courriels pointent vers `127.0.0.1` et restent dans Mailpit : un invité ne peut pas les ouvrir.
- Après une modification du code, relancer la commande : cette interface compilée ne se met pas à jour toute seule.

Pour arrêter : `Ctrl+C` dans le terminal, puis `.\docs\start-stageensa.ps1 -Stop`.

### 3.6 Se connecter

Le lanceur prend `STAGEENSA_DEMO_PASSWORD` dans le processus puis, à défaut, extrait uniquement cette clé du fichier local. Les authentifications s'effectuent avec des cookies distincts, le jeton CSRF et une déconnexion par profil. Un échec masque la valeur pour le groupe concerné. Vérifier le secret de lancement ou le changement individuel avant d'envisager une remise à zéro. Les comptes désactivés, en attente d'invitation ou identifiés comme personnalisés n'affichent pas de mot de passe.

En profil demo, `STAGEENSA_DEMO_ACCOUNTS_FILE` désigne `.run/comptes-demo.json`. Le lanceur retire l'ancien fichier avant le démarrage. Le serveur écrit les cinq champs de présentation par remplacement atomique, uniquement pour une base terminée par `_demo` et pour le domaine fictif et ses sous-domaines. Sans variable, aucun export. L'annuaire reflète le démarrage courant. Après un changement de compte, faire `-Stop` puis `-NoSeed` pour l'actualiser. Voir [DEMONSTRATION.md](DEMONSTRATION.md).

La clé de courriel configurée dans Spring reste prioritaire. Pour les anciennes installations dépourvues de cette clé, le lanceur de démo fournit une clé de secours aléatoire indépendante, protégée par Windows DPAPI pour l'utilisateur courant dans `.run/courrier-demo.dpapi`. Conserver ce fichier tant que des messages chiffrés avec cette clé sont en attente. Le mode dev demande sa propre configuration. Le lanceur local refuse le mode prod.

| Profil | Adresse |
| --- | --- |
| Coordination Informatique | `coord.info@stageensa.example` |
| Coordination Génie | `coord.genie@stageensa.example` |
| Étudiant | `amine.aitali@etu.stageensa.example` |
| Entreprise | `rh@atlas.stageensa.example` |
| Tuteur | `tuteur@oasis.stageensa.example` |
| Enseignante | `fatima.amrani@ens.stageensa.example` |

## 4. Assistant Passage (extension optionnelle)

L'assistant documentaire n'est requis par aucune fonctionnalité F ni règle RG. Le PDF cite seulement les LLM parmi les technologies recommandées. L'application fonctionne entièrement sans lui. Le bouton de l'assistant reste affiché ; une question reçoit alors « L'assistant est momentanément indisponible » (HTTP 503, `RAG_UNAVAILABLE`).

Pour l'activer, il faut Python 3.12, l'environnement `backend/rag/.venv` et deux clés NVIDIA dans `backend/rag/.env` (non versionné). La procédure complète est dans [backend/rag/README.md](../backend/rag/README.md).

Le texte des questions documentaires est envoyé au service NVIDIA : ne pas y saisir de données personnelles. Spring lance le processus Python à la première question. Le script de lancement renseigne `STAGEENSA_RAG_PYTHON` si `backend/rag/.venv` existe.

## 5. Tests

| Niveau | Commande | Base |
| --- | --- | --- |
| Backend : unitaires et intégration MySQL | `cd backend; .\mvnw.cmd -B -ntp clean verify` | `stageensa_test`, vidée par les tests |
| Frontend | `cd frontend; npm run lint; npm run typecheck; npm test; npm run build` | aucune |
| Bout en bout, lecture | `cd frontend; npm run test:e2e` | API démo démarrée |
| Bout en bout, écritures et captures | `$env:STAGEENSA_E2E_WRITE='1'; $env:STAGEENSA_CAPTURES='1'; npm run test:e2e` | `stageensa_demo` fraîchement seedée, à relancer ensuite |
| Script de lancement | `powershell -ExecutionPolicy Bypass -File scripts\test-start-stageensa.ps1` | aucune |
| Générateur de `.env` | `node --test scripts/init-env.test.mjs` | aucune |
| Assistant | `python -m unittest discover -s backend/rag`, puis `$env:STAGEENSA_E2E_RAG='1'; npm run test:e2e -- assistant.spec.ts` | appels réels au service NVIDIA |

Avant `clean verify`, arrêter l'application : `.\docs\start-stageensa.ps1 -Stop -KeepDocker`. Sinon Windows verrouille le JAR et la construction reste incomplète. La commande demande aussi `STAGEENSA_MAIL_KEY` (§ 10) et l'historique Git complet, avec `origin/main`, pour le contrôle de format.

Variables utiles :

- Playwright : `STAGEENSA_DEMO_PASSWORD` est obligatoire. `STAGEENSA_E2E_URL` sert si Vite tourne déjà. `STAGEENSA_BROWSER=chrome` remplace Edge. `STAGEENSA_CAPTURES_DIR` produit les captures dans un dossier séparé.
- Tests Java : `STAGEENSA_TEST_DB_*` désigne la base de test, `STAGEENSA_MAILPIT_API` l'API de Mailpit.

Les scénarios détaillés sont dans [TESTING.md](../TESTING.md), et les preuves datées dans [validation/](validation/README.md).

## 6. Arrêt

| Action | Commande |
| --- | --- |
| API ou Vite lancés à la main | `Ctrl+C` dans leur terminal |
| Tout ce que le script a lancé | `.\docs\start-stageensa.ps1 -Stop` |
| Conteneurs seuls (données conservées) | `docker compose stop` |

`docker compose down -v` supprime le volume MySQL et **toutes les données** : travail, test et démonstration. À n'utiliser qu'en connaissance de cause, et jamais avant d'avoir sauvegardé ce qui doit l'être.

## 7. Opérations courantes

| Besoin | Commande ou action |
| --- | --- |
| Recréer le jeu de démonstration | `.\docs\start-stageensa.ps1 -Seed`, ou relancer le jar avec `STAGEENSA_DEMO_SEED='true'` |
| Consulter la base | `docker compose exec mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" stageensa_demo'` |
| Lire les courriels envoyés | Mailpit, http://127.0.0.1:8025 |
| Exporter le contrat d'API | `Invoke-WebRequest http://127.0.0.1:8080/api/v1/openapi -OutFile docs\api\openapi.json` |
| Importer dans Postman | Import, puis fichier `docs/api/openapi.json`, ou l'URL ci-dessus |
| Régénérer les diagrammes | Voir [uml/README.md](uml/README.md) (PlantUML et Graphviz requis) |
| Mesurer les performances (REC-02) | [validation/rec02-volume.sql](validation/rec02-volume.sql) puis [validation/rec02-mesure.sh](validation/rec02-mesure.sh), sur une base de démo jetable |

## 8. Dépannage

| Symptôme | Cause probable | Solution |
| --- | --- | --- |
| `Port 8080 occupé par un autre programme` | Un autre projet, souvent un conteneur Docker, utilise ce port | Rien à faire : le lanceur prend le port libre suivant pour l'API. L'adresse du site ne change pas |
| `Le port 5173 appartient à un autre programme` | Un autre serveur occupe le port du site | `.\docs\start-stageensa.ps1 -Status`, puis `-Stop`, ou `-WebPort 5174` |
| `Method 'GET' is not supported` ou un écran récent qui ne charge pas | L'interface se met à jour seule, mais l'API tourne encore avec l'ancienne version | `.\docs\start-stageensa.ps1 -Stop`, puis `.\docs\start-stageensa.ps1`. Les données sont conservées. |
| `Le moteur Docker ne répond pas` | Docker Desktop arrêté | Démarrer Docker Desktop. Le script tente de le lancer lui-même. |
| `Communications link failure` dans `.run\backend.log` | MySQL arrêté ou mauvais port | `docker compose ps`. Vérifier `STAGEENSA_DB_PORT` (3307 avec Docker). |
| `Seed de démonstration refusé : la base « … » ne se termine pas par _demo` | Seed demandé sur une base de travail | Utiliser `stageensa_demo` ou un autre nom en `_demo` |
| `clean verify` échoue : jar verrouillé | L'API tourne depuis `target\` | Arrêter l'API puis relancer |
| `npm ci` échoue avec `EPERM … unlink`, puis `vite` est introuvable | L'application tournait pendant l'installation | Fermer les terminaux qui servent l'interface, puis relancer la commande du § 3.5 : elle arrête l'instance et réinstalle les dépendances |
| `aucun attribut manifest principal` dans `.run\backend.err.log` | JAR incomplet : construit pendant que l'API tournait | Relancer : le script détecte ce JAR et le reconstruit |
| `Blocked request. This host … is not allowed` sur l'adresse partagée | Interface lancée sans autoriser le domaine du tunnel | Relancer la commande complète du § 3.5 |
| `STAGEENSA_MAIL_KEY doit contenir 32 octets en Base64` | Clé absente d'un ancien `.env` | Lancer avec le script ou la commande du § 3.5, ou ajouter la clé (§ 10) |
| Heures de soutenance décalées d'une heure | JDK antérieur à 21.0.13 (base de fuseaux de Casablanca) | Installer JDK 21.0.13 ou plus récent |
| `403` sur une requête POST faite à la main | Jeton CSRF absent | Appeler `GET /api/v1/session/csrf`, puis recopier la valeur du **cookie** `XSRF-TOKEN` dans l'en-tête `X-XSRF-TOKEN`. La valeur change à la connexion : la relire. Exemple complet dans le [README](../README.md#15-api) |
| « Try it out » dans Swagger renvoie `401` ou `403` | La page est publique, mais les routes métier exigent une session et le jeton CSRF | Se connecter dans l'application, puis ouvrir Swagger par la même origine : http://127.0.0.1:5173/api/v1/docs. Les cookies de session sont alors partagés. |
| Aucun courriel dans Mailpit | SMTP mal dirigé ou tâches planifiées désactivées | `STAGEENSA_SMTP_HOST` et `STAGEENSA_SMTP_PORT` vers Mailpit, `STAGEENSA_JOBS_ENABLED=true`. Envoi environ 10 s après l'action. |
| Le script refuse de s'exécuter | Politique d'exécution de PowerShell | Lancer `docs\start-stageensa.cmd`, ou `powershell -ExecutionPolicy Bypass -File docs\start-stageensa.ps1` |
| L'assistant répond « momentanément indisponible » | Python, index ou clés absents | Voir [backend/rag/README.md](../backend/rag/README.md). Le reste de l'application n'est pas affecté. |

## 9. Variables d'environnement (noms seulement)

Les valeurs se trouvent dans `.env`. [`.env.example`](../.env.example) en donne la liste commentée.

| Domaine | Variables |
| --- | --- |
| Base | `STAGEENSA_DB_HOST`, `STAGEENSA_DB_PORT`, `STAGEENSA_DB_NAME`, `STAGEENSA_DB_USER`, `STAGEENSA_DB_PASSWORD`, `STAGEENSA_MYSQL_PUBLISHED_PORT`, `STAGEENSA_MYSQL_ROOT_PASSWORD`, `STAGEENSA_TEST_DB_NAME`, `STAGEENSA_DEMO_DB_NAME` |
| Courriel | `STAGEENSA_SMTP_HOST`, `STAGEENSA_SMTP_PORT`, `STAGEENSA_SMTP_USERNAME`, `STAGEENSA_SMTP_PASSWORD`, `STAGEENSA_MAIL_FROM`, `STAGEENSA_MAILPIT_UI_PORT`, `STAGEENSA_MAIL_KEY` (§ 10) |
| Application | `STAGEENSA_HTTP_PORT`, `STAGEENSA_APP_URL`, `STAGEENSA_ZONE_ID`, `STAGEENSA_JOBS_ENABLED`, `SPRING_PROFILES_ACTIVE` |
| Amorçage et démonstration | `STAGEENSA_BOOTSTRAP_COORDINATOR_EMAIL`, `STAGEENSA_BOOTSTRAP_COORDINATOR_PASSWORD`, `STAGEENSA_BOOTSTRAP_COORDINATOR_NAME`, `STAGEENSA_DEMO_PASSWORD`, `STAGEENSA_DEMO_SEED`. Posées par le lanceur : `STAGEENSA_DEMO_ACCOUNTS_FILE`, `STAGEENSA_DEMO_MAIL_FALLBACK` |
| Frontend et tests | `STAGEENSA_API`, `STAGEENSA_E2E_URL`, `STAGEENSA_E2E_WRITE`, `STAGEENSA_CAPTURES`, `STAGEENSA_CAPTURES_DIR`, `STAGEENSA_BROWSER`, `STAGEENSA_VISUAL_DIR`, `STAGEENSA_E2E_RAG`, `STAGEENSA_MAILPIT_API`, `STAGEENSA_TEST_DB_*` |
| Assistant | `STAGEENSA_RAG_PYTHON`, `STAGEENSA_RAG_DIR`. Les clés NVIDIA sont dans `backend/rag/.env`. |

## 10. Clé des courriels et invitations

Les liens d'invitation et de réinitialisation attendent leur envoi dans la base, chiffrés avec `STAGEENSA_MAIL_KEY`. L'API refuse de démarrer sans cette clé de 32 octets au format Base64.

| Situation | Que faire |
| --- | --- |
| Nouvelle installation | Rien : `node scripts/init-env.mjs` génère la clé |
| Ancien `.env` sans clé, démonstration lancée par le script | Rien : le lanceur fournit une clé de secours (§ 3.6) |
| Ancien `.env` sans clé, lancement manuel ou mode `dev` | Ajouter la clé avec la commande ci-dessous |

À lancer une seule fois, depuis la racine, et uniquement si la clé est absente de `.env`. La valeur n'est pas affichée :

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); Add-Content -LiteralPath .env -Value "`r`nSTAGEENSA_MAIL_KEY=$([Convert]::ToBase64String($b))"
```

Règles à respecter :

- Garder la même clé au redémarrage et sur toutes les instances tant que des courriels attendent leur envoi.
- Ne jamais l'afficher, ni la réutiliser comme mot de passe.
- Régler `STAGEENSA_APP_URL` sur l'adresse de l'interface, sans barre finale : elle sert à construire les liens.
- Envoyer uniquement vers Mailpit en local, avec `STAGEENSA_JOBS_ENABLED=true`. Ne pas activer de trace HTTP ou SMTP qui contienne le corps des messages.

### Suivre une invitation

1. La coordination crée un enseignant, ou un responsable d'entreprise ajoute un tuteur.
2. Le titulaire reçoit un lien dans Mailpit, http://127.0.0.1:8025. Il est valable 72 heures et sert une seule fois.
3. Il choisit son mot de passe, puis se connecte.

Si le lien a expiré, la personne qui a le droit d'inviter peut le renvoyer. Un mot de passe oublié suit le même parcours, avec un lien valable une heure et trois demandes par heure au maximum. Les demandes d'oubli attendent dans une file en mémoire de 256 places : après un redémarrage ou une saturation, refaire la demande.

### Passer une base existante à la migration V3

1. Garder `STAGEENSA_DEMO_SEED=false` : le seed efface la base.
2. Arrêter les anciennes instances, puis sauvegarder la base.
3. Restaurer la sauvegarde sur une instance isolée pour la vérifier.
4. Configurer la clé et démarrer la nouvelle version. Flyway applique les migrations manquantes (V3, puis V4).
5. Contrôler l'historique Flyway et la connexion d'un compte antérieur.

Pour revenir en arrière, arrêter l'application, restaurer la sauvegarde V2 sur une instance distincte, la contrôler, puis y connecter l'ancienne version. Invalider les sessions et les liens en circulation. Ne jamais modifier une migration déjà appliquée. Ce retour arrière n'a pas été testé de bout en bout. Si des données ont été écrites depuis la mise à jour, préférer une nouvelle migration corrective.

### Clé perdue ou compromise

1. Suspendre l'envoi des courriels.
2. Dans une même transaction, révoquer les liens restants et effacer les messages chiffrés en attente.
3. Changer la clé et redémarrer.
4. Renvoyer les invitations depuis l'application.

Ne jamais afficher le contenu des lignes ni des courriels dans la console.

## 11. Contrôles de qualité et intégration continue

`clean verify` contrôle aussi l'architecture (ArchUnit), la couverture (JaCoCo), le format (Spotless) et les défauts connus (SpotBugs). Côté interface, `npm run format:check`, `npm run coverage`, `npm run size-limit` et `npm run knip` complètent les tests. Les commandes exactes et leurs résultats sont dans la [recette du lot 0](lot-0/RECETTE.md).

Le workflow [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) rejoue ces contrôles à chaque envoi sur GitHub, sans rien publier. Les parcours navigateur s'ajoutent sur `main` et la nuit. Aucun secret n'est à configurer : la base MySQL du workflow est jetable et son mot de passe est tiré au hasard à chaque exécution.

**Analyse OWASP.** Elle tourne chaque nuit, ou à la demande depuis l'onglet Actions (« Run workflow »), et n'est pas bloquante : un avertissement et le rapport `rapport-owasp` donnent le résultat. Sans clé, la base NVD peut refuser les requêtes et l'analyse reste incomplète. Une clé gratuite se demande sur le site du NVD, puis s'ajoute dans les secrets Actions du dépôt sous le nom `NVD_API_KEY`. État au 19 décembre 2026 : `CVE-2026-144292` (DOMPurify 3.4.17, dans Swagger UI 5.36.0) reste signalée. Elle vise l'option `SAFE_FOR_TEMPLATES`, que Swagger UI n'active pas. Mettre à jour `swagger-ui.version` dès qu'une version embarque DOMPurify 3.5.0.

**Exceptions de sécurité.** Trivy bloque toute vulnérabilité critique qui a un correctif. Deux failles de `spring-webmvc` 6.2.19 sont acceptées jusqu'au 31 mars 2027 dans [`.trivyignore.yaml`](../.trivyignore.yaml) : `CVE-2026-47884` (`XsltView`) et `CVE-2026-47890` (fragments de vue envoyés par SSE). StageENSA n'utilise aucune de ces fonctions (l'assistant envoie du JSON par SSE, sans fragment de vue) et la série 6.2 n'a pas de correctif public : il faut Spring 7, donc Spring Boot 4. Avant l'échéance, migrer ou réexaminer ces exceptions. Ne pas ajouter de vue XSLT ni de fragments SSE d'ici là.

Ne jamais diriger les tests ni le seed vers une base de travail.
