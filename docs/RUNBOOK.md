# RUNBOOK — Lancer et exploiter StageENSA en local

Ce guide décrit le lancement complet, automatique ou manuel. Il couvre MySQL 8.4, Mailpit, l'API Spring Boot et l'interface React, ainsi que l'assistant optionnel, les tests, l'arrêt et le dépannage.

Toutes les commandes se lancent depuis la **racine du projet** (le dossier qui contient `compose.yaml`), dans PowerShell sous Windows.

Les secrets restent dans le fichier `.env`, qui n'est pas versionné. Ni ce guide ni le script n'affichent son contenu. Toutes les données sont fictives.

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
| 5173 | Vite | — |

## 2. Lancement automatique (script)

Le script [`docs/start-stageensa.ps1`](start-stageensa.ps1) enchaîne les étapes suivantes :

1. Vérifier Java, Node, `.env` et les ports.
2. Lancer `docker compose up -d --wait`.
3. Créer la base de démonstration si besoin.
4. Compiler le jar s'il manque.
5. Démarrer l'API et Vite en arrière-plan.
6. Attendre que l'API soit saine et que le seed soit terminé.
7. Ouvrir le navigateur.

Les journaux et les PID vont dans `.run/`, ignoré par Git.

Démonstration, avec un jeu fictif créé automatiquement si la base est vide :

```powershell
.\docs\start-stageensa.ps1
```

Démonstration avec un jeu fictif recréé à neuf (à lancer le matin de la soutenance) :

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
| `-Seed` / `-NoSeed` | Forcer ou interdire la recréation du jeu fictif. Sans option, le seed n'a lieu que si la base de démo est vide. |
| `-Build` | Recompiler le jar (`mvnw package -DskipTests`) avant le lancement |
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

Les migrations Flyway V1 et V2 s'appliquent au premier démarrage. Si aucun coordinateur n'existe, un compte d'amorçage est créé à partir des variables `STAGEENSA_BOOTSTRAP_COORDINATOR_*`.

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

### 3.4 Interface React (terminal 2)

```powershell
cd frontend; npm ci; npm run dev
```

Vite sert http://127.0.0.1:5173 et relaie `/api` vers `STAGEENSA_API`, ou `http://127.0.0.1:8080` par défaut. Le port 5173 est imposé (`strictPort`). Pour un autre port : `npm run dev -- --port 5174`.

Build de production servi localement :

```powershell
cd frontend; npm run build; npm run preview
```

Le build est servi sur http://127.0.0.1:4173, avec le même proxy.

### 3.5 Se connecter

Le mot de passe de tous les comptes fictifs est la valeur de `STAGEENSA_DEMO_PASSWORD` dans `.env`. Les adresses et le déroulé par moment figurent dans [DEMONSTRATION.md](DEMONSTRATION.md).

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
| Assistant | `python -m unittest discover -s backend/rag`, puis `$env:STAGEENSA_E2E_RAG='1'; npm run test:e2e -- assistant.spec.ts` | appels réels au service NVIDIA |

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
| `Le port 8080 est déjà utilisé` | Une API tourne déjà | `.\docs\start-stageensa.ps1 -Status`, puis `-Stop`, ou `-ApiPort 8081` |
| `Le moteur Docker ne répond pas` | Docker Desktop arrêté | Démarrer Docker Desktop. Le script tente de le lancer lui-même. |
| `Communications link failure` dans `.run\backend.log` | MySQL arrêté ou mauvais port | `docker compose ps`. Vérifier `STAGEENSA_DB_PORT` (3307 avec Docker). |
| `Seed de démonstration refusé : la base « … » ne se termine pas par _demo` | Seed demandé sur une base de travail | Utiliser `stageensa_demo` ou un autre nom en `_demo` |
| `clean verify` échoue : jar verrouillé | L'API tourne depuis `target\` | Arrêter l'API puis relancer |
| Heures de soutenance décalées d'une heure | JDK antérieur à 21.0.13 (base de fuseaux de Casablanca) | Installer JDK 21.0.13 ou plus récent |
| `403` sur une requête POST faite à la main | Jeton CSRF absent | Lire `/api/v1/session/csrf` et renvoyer l'en-tête `X-XSRF-TOKEN` avec le cookie |
| « Try it out » dans Swagger renvoie `401` ou `403` | La page est publique, mais les routes métier exigent une session et le jeton CSRF | Se connecter dans l'application, puis ouvrir Swagger par la même origine : http://127.0.0.1:5173/api/v1/docs. Les cookies de session sont alors partagés. |
| Aucun courriel dans Mailpit | SMTP mal dirigé ou tâches planifiées désactivées | `STAGEENSA_SMTP_HOST` et `STAGEENSA_SMTP_PORT` vers Mailpit, `STAGEENSA_JOBS_ENABLED=true`. Envoi environ 10 s après l'action. |
| Le script refuse de s'exécuter | Politique d'exécution de PowerShell | Lancer `docs\start-stageensa.cmd`, ou `powershell -ExecutionPolicy Bypass -File docs\start-stageensa.ps1` |
| L'assistant répond « momentanément indisponible » | Python, index ou clés absents | Voir [backend/rag/README.md](../backend/rag/README.md). Le reste de l'application n'est pas affecté. |

## 9. Variables d'environnement (noms seulement)

Les valeurs se trouvent dans `.env`. [`.env.example`](../.env.example) en donne la liste commentée.

| Domaine | Variables |
| --- | --- |
| Base | `STAGEENSA_DB_HOST`, `STAGEENSA_DB_PORT`, `STAGEENSA_DB_NAME`, `STAGEENSA_DB_USER`, `STAGEENSA_DB_PASSWORD`, `STAGEENSA_MYSQL_PUBLISHED_PORT`, `STAGEENSA_MYSQL_ROOT_PASSWORD`, `STAGEENSA_TEST_DB_NAME`, `STAGEENSA_DEMO_DB_NAME` |
| Courriel | `STAGEENSA_SMTP_HOST`, `STAGEENSA_SMTP_PORT`, `STAGEENSA_SMTP_USERNAME`, `STAGEENSA_SMTP_PASSWORD`, `STAGEENSA_MAIL_FROM`, `STAGEENSA_MAILPIT_UI_PORT` |
| Application | `STAGEENSA_HTTP_PORT`, `STAGEENSA_APP_URL`, `STAGEENSA_ZONE_ID`, `STAGEENSA_JOBS_ENABLED`, `SPRING_PROFILES_ACTIVE` |
| Amorçage et démonstration | `STAGEENSA_BOOTSTRAP_COORDINATOR_EMAIL`, `STAGEENSA_BOOTSTRAP_COORDINATOR_PASSWORD`, `STAGEENSA_BOOTSTRAP_COORDINATOR_NAME`, `STAGEENSA_DEMO_PASSWORD`, `STAGEENSA_DEMO_SEED` |
| Frontend et tests | `STAGEENSA_API`, `STAGEENSA_E2E_URL`, `STAGEENSA_E2E_WRITE`, `STAGEENSA_CAPTURES`, `STAGEENSA_CAPTURES_DIR`, `STAGEENSA_BROWSER`, `STAGEENSA_E2E_RAG`, `STAGEENSA_MAILPIT_API`, `STAGEENSA_TEST_DB_*` |
| Assistant | `STAGEENSA_RAG_PYTHON`, `STAGEENSA_RAG_DIR`. Les clés NVIDIA sont dans `backend/rag/.env`. |

## Vérification C0

Les commandes et l'isolation de MySQL figurent dans [la recette](lot-0/RECETTE.md). Ne jamais pointer les tests ni le seed vers une base de travail. Configurer CI_MYSQL_PASSWORD comme secret Actions dédié au service MySQL jetable, sans valeur publiée. Le contrôle de contrats exige l'historique de main. Aucune publication dans le workflow.

## Invitations et récupération · C1

Fournir STAGEENSA_MAIL_KEY au processus Java, au format Base64 de 32 octets aléatoires. Garder la même clé sur toutes les instances et au redémarrage tant qu'il reste des enveloppes à traiter. Variable distincte des mots de passe. Pour une session PowerShell locale neuve uniquement, utiliser `$env:STAGEENSA_MAIL_KEY = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))`. Ne jamais afficher sa valeur. Définir STAGEENSA_APP_URL sur l'origine de la SPA, sans barre finale, et envoyer uniquement au SMTP local Mailpit. Laisser les tâches activées. Ne pas activer les traces HTTP ou SMTP avec le corps des requêtes.

Avant V3, sauvegarder le schéma, vérifier la restauration sur une instance isolée, interrompre les anciens distributeurs et contrôler les files. Vérifier les sommes Flyway puis les comptes préexistants après migration. Le seed demo est destructif, garder STAGEENSA_DEMO_SEED=false pour la montée de version. Pour le retour arrière, arrêter les producteurs et le distributeur, isoler les courriels sensibles encore en attente. Restaurer la sauvegarde V2 sur une instance distincte et vérifier l'intégrité avant de repointer l'ancienne version. Invalider les sessions et les liens en circulation. Ne jamais réécrire les migrations appliquées. Après ouverture en écriture, préférer une correction additive pour conserver les changements de secrets. Le retour arrière n'est pas validé par le seul test de migration.

Pour une clé perdue ou compromise, suspendre la distribution, révoquer les liens restants et effacer les enveloppes dans la même transaction. Renouveler la clé côté serveur, relancer les traitements puis renvoyer les invitations autorisées. En cas de doute, ne pas afficher le corps des lignes ni les courriels en console. La file de récupération asynchrone est bornée à 256 demandes et volatile. En cas de saturation ou de redémarrage avant traitement, la personne peut redemander un lien.
