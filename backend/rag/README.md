# Assistant Passage pour StageENSA

L’assistant est une extension du projet JEE. Spring gère la session, les droits, les limites et le flux HTTP. Un processus Python lancé à la première requête échange des messages JSON avec Spring par des tubes privés. Il utilise Chroma local et NVIDIA NIM. Les fonctions universitaires sont indépendantes de ce processus.

## Démarrage local sous Windows

Depuis la racine de StageENSA, avec Python 3.12, le PDF de l’école à la racine et les deux guides `PRODUCT.md` et `DESIGN.md`, préparer un environnement dédié si les dépendances manquent.

```powershell
python -m venv backend/rag/.venv
$env:STAGEENSA_RAG_PYTHON = (Resolve-Path backend/rag/.venv/Scripts/python.exe).Path
& $env:STAGEENSA_RAG_PYTHON -m pip install -r backend/rag/requirements.txt
if (!(Test-Path backend/rag/.env)) {
  Copy-Item backend/rag/.env.example backend/rag/.env
}
```

Renseigner localement `NVIDIA_API_KEY` et `NVIDIA_BACKUP_KEY` dans `backend/rag/.env` avec deux clés distinctes. Les variables du processus de même nom ont priorité. Le fichier et le répertoire `.index/` sont ignorés par Git. Utiliser uniquement les clés du service NVIDIA dans ce fichier. Le navigateur utilise le proxy de Vite et le cookie Spring.

```powershell
& $env:STAGEENSA_RAG_PYTHON backend/rag/assistant.py --ingest
& $env:STAGEENSA_RAG_PYTHON -m unittest discover -s backend/rag
```

Si Python et les dépendances sont déjà disponibles sur le PATH, `python backend/rag/assistant.py --ingest` suffit. Lancer ensuite Spring et React selon le [README du projet](../../README.md), en conservant la variable du processus dans le terminal Spring. Le serveur reconnaît la racine du dépôt et le dossier `backend/` comme répertoires de lancement. Ailleurs, définir `STAGEENSA_RAG_DIR` sur le chemin absolu de `backend/rag`. Une modification des clés ou des modèles prend effet après redémarrage du backend.

## Recherche et confidentialité

- La commande `--ingest` découpe le PDF en fonctionnalités, règles et passages paginés. Elle ajoute les paragraphes des guides produit et d’interface. Elle envoie les textes du corpus au [modèle d’embeddings NVIDIA](https://build.nvidia.com/nvidia/nemotron-3_5-embed-1b/apireference) par lots de 16. Les embeddings de requête utilisent le mode `query`, les documents le mode `passage`.
- Chroma cherche les 12 passages les plus proches par cosinus. Un score combinant similarité et recouvrement lexical retient jusqu’à 6 candidats. Le [modèle de dialogue NVIDIA](https://build.nvidia.com/nvidia/nemotron-3.5-lightning-30b-a3b/apireference) sélectionne jusqu’à deux références. Le serveur restitue uniquement leurs extraits et leurs sources. Il refuse les références inconnues et répond « Je ne sais pas » si rien ne convient. La sélection peut manquer de pertinence. Vérifier la référence pour toute décision.
- Le texte des questions documentaires et, pour une relance, les deux dernières questions pertinentes peuvent être transmis à NVIDIA. Le contexte de session est distinct par utilisateur. Les notifications, propositions, candidatures et états de convention personnels pris en charge viennent des services Spring autorisés. Ces chiffres sont traités localement. Chroma contient exclusivement le corpus documentaire. Les chiffres du PDF décrivent les valeurs initiales. Les décisions métier restent soumises aux paramètres annuels du serveur.
- La réindexation compare le contenu et le modèle par empreinte puis publie le nouvel index complet par remplacement atomique du pointeur. Relancer la commande après modification du corpus, de préférence hors service, ou utiliser la route de coordination. Un échec laisse l’ancien index actif. La version précédente reste sur disque.
- Les délais dépassés, erreurs de connexion, réponses 401, 408, 429 et erreurs serveur entraînent une bascule vers le secours si disponible. Trois essais au maximum avec pauses de 0,4 et 0,8 seconde. Le secours reste prioritaire une minute. Seuls le type d’erreur ou le statut et la bascule sont journalisés. Deux clés identiques comptent comme une seule.

## Contrat HTTP

Les quatre routes nécessitent une session active. Les POST utilisent le jeton `X-XSRF-TOKEN` obtenu sur `/api/v1/session/csrf`. Le frontend utilise la même origine. Les requêtes CORS d’origines tierces ne bénéficient d’aucune autorisation. Le corps des deux routes de dialogue accepte par exemple `{"question":"Comment est calculée la note du PFE ?","reset":true}`. Le champ `reset` facultatif démarre une conversation.

| Route | Comportement |
| --- | --- |
| `POST /api/chat` | Objet JSON avec `answer`, `sources` et trois `suggestions`. |
| `POST /api/chat/stream` | SSE par extraits vérifiés. Événements `passage` avec `text` et éventuellement `source`, puis `done` avec trois suggestions. En cas d’interruption après le début du flux, événement `error`. |
| `POST /api/ingest` | Coordination uniquement. Relit le corpus prédéfini et retourne `count`. Une demande par minute et par compte. |
| `GET /api/health` | Vérifie la configuration et l’index local. `ready` et `backup` sont des booléens. La validité distante des clés se teste avec une question réelle. 20 demandes par minute et par compte. |

Le chat accepte 1 à 500 caractères, 12 questions par minute et par compte sur les deux routes cumulées. Limites locales à l’instance. Un seul processus traite les demandes en série. Une attente supérieure à trois secondes pour entrer dans le traitement renvoie 429. Les autres erreurs significatives sont 400 (validation), 401 (session), 403 (autorisation ou CSRF) et 503 (indisponibilité).

Pour la recette navigateur, utiliser la démo jetable et les variables de [TESTING.md](../../TESTING.md), puis ajouter `$env:STAGEENSA_E2E_RAG='1'` et lancer `npm run test:e2e -- assistant.spec.ts` depuis `frontend/`. Les scénarios documentaires font de vrais appels NVIDIA. La panne 503 de l’interface et les erreurs de transport des tests Python sont simulées.
