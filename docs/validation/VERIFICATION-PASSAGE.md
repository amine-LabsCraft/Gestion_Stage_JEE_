# StageENSA — Vérification du 12 décembre 2026

Les 133 tests de la campagne finale sont passés. La démonstration couvre le parcours universitaire et l’assistant Passage. Le point F1.5 reste soumis à l’encadrant. Le bilan concerne les sources locales incluant les modifications de Claude et les corrections de recette. Les résultats datés antérieurs sont conservés dans le [bilan de Claude](RECETTE-2026-12-12.md).

## Contrôle du sujet

| Vérification | Résultat |
| --- | --- |
| Références du PDF | Les 36 fonctionnalités des pages 4 et 5 et les 48 règles des pages 6 à 8 sont toutes présentes dans la [traçabilité](../TRACABILITE.md), avec les bons numéros de page, une preuve renseignée et les classes de tests citées dans le dépôt. |
| Statuts issus de la matrice | 35 fonctionnalités conformes, F1.5 à clarifier et 48 règles classées conformes. Ces statuts s’appuient sur les preuves du projet et les suites rejouées. Le comptage des références à lui seul ne garantit pas tous les cas métier. |
| Conception | Les 9 sources PlantUML requises D1 à D5 et leurs 9 SVG lisibles par un analyseur XML sont présents. D6 et D7 complètent le dossier. L’énoncé les évoque p. 2, puis détaille D1 à D5 p. 9 et 10. Les rendus de D3-S3 et D5 candidature avaient été retouchés manuellement. Leur régénération à partir des sources reste à vérifier. |
| Remise | Sources, jeu de démo, README et [rapport](../RAPPORT.md) en 7 sections. Les liens locaux du rapport, du README, de la traçabilité et de la démonstration ont été vérifiés. |
| Données avant écriture | 42 étudiants, 12 entreprises, 28 offres et 71 candidatures pour des minima de 30, 10, 25 et 60. Également 18 conventions, 10 soutenances et 7 PV. Contrôles SQL sans doublon de candidature, candidature hors filière, convention liée à une candidature non confirmée ou jury existant de taille incorrecte. |

### Points à trancher ou améliorer

1. **Portée de F1.5.** Le profil étudiant offre CV, compétences et liens. L’édition par l’entreprise, l’enseignant et le coordinateur reste en attente. L’encadrant doit également confirmer la conservation du barème du PV d’origine en cas de rectification (D09) et l’effet d’une annulation avant signature (D11). Actuellement un nouveau stage du même type et de la même année reste bloqué. [Questions et options](QUESTIONS-ENCADRANT.md)
2. **Notifications et avenant.** La page affiche les 100 dernières notifications et l’API en sert au maximum 200. Prévoir l’accès aux plus anciennes. Le formulaire d’avenant n’expose pas les champs `newTutorId` et `newMissions` acceptés par le backend. Ces extensions amélioreraient le parcours existant.
3. **Charge.** La file de validation est paginée. Les listes de conventions et de soutenances restent chargées en entier. Sur des promotions beaucoup plus grandes, mesurer et paginer ces lectures. L’assistant sérialise ses requêtes sur un processus local et peut répondre 429 en cas d’attente supérieure à 3 s.

## Recette reproductible

Windows, Java 21, MySQL 8.4.13 dans deux conteneurs distincts, Mailpit, Python 3.12, Chrome et Vite. Les tests d’intégration nettoient leur schéma. L’amorçage de démo recrée le sien. Réserver ces opérations à des bases synthétiques jetables. Les commandes détaillées et les variables figurent dans [TESTING.md](../../TESTING.md) et le [guide RAG](../../backend/rag/README.md).

| Suite | Preuve obtenue |
| --- | --- |
| Maven, depuis backend | `.\mvnw.cmd -B -ntp -o clean verify` a exécuté 71 tests avant intégration, puis 72 avec le contrôle HTTP du chat. Aucun échec ou test ignoré. Flyway V1 et V2 appliquées sur les schémas vierges. |
| Frontend | `npm run lint`, `npm run typecheck`, `npm test` et `npm run build` réussis. Vitest a exécuté 18 tests dans 6 fichiers. |
| Python | 9 tests sans réseau pour les délais dépassés, 401, 429, 503, 400, les reprises bornées, le doublon de clés, l’injection, les extraits, le hors sujet et la confidentialité des données de session. |
| Navigateur | 30 scénarios avant ajout du widget. Les 34 scénarios de la campagne finale ont réussi avec écritures, captures et les 4 tests de l’assistant. Chrome, vérifications clavier, axe et affichage du chat à 320, 375 et 1 440 px. Les 4 tests de l’assistant ont aussi réussi sur le build servi par Vite Preview. |
| Redémarrage | Après les inscriptions et écritures Playwright, redémarrage avec `STAGEENSA_DEMO_SEED=false`. Les 43 étudiants, 13 entreprises, 29 offres, 72 candidatures, 18 conventions et 467 événements d’audit persistent, ainsi que l’enseignant créé pendant la recette. L’index Chroma est disponible et le dossier d’Amine répond HTTP 200. |
| Documents, courriels et CSV | 14 conventions et 7 PV téléchargés via l’API de coordination, ouverts et contrôlés pour la présence d’une référence CONV-. Les 3 exports CSV ont retourné 200. Mailpit a capturé 44 messages sur la boîte de recette partagée après la première campagne intégrée. |
| Validation d’offres | Ajout de données fictives dans la démo isolée. Pour 500 puis 501 décisions, total du tableau de bord identique, 500 puis 501 identifiants distincts. À la taille 100, la sixième page passe de zéro à une ligne et la septième reste vide. |

Deux tests intermittents ont été réparés. Le premier attend maintenant le résultat de recherche unique et cible le compte jusque dans le dialogue de désactivation. Le second récupère la valeur de l’option choisie et vérifie sa stabilisation avant les liens filtrés. Ce dernier scénario a réussi quatre exécutions isolées consécutives.

## Charge de l’API métier

Après les écritures du navigateur et l’ajout des données de [REC-02](rec02-volume.sql), le schéma contenait 543 étudiants et 2 072 candidatures. Douze lectures de listes et de tableaux de bord ont reçu 20 appels de préchauffage puis 200 mesures chacune, avec un p95 de 4,8 à 14,5 ms selon la route. Le premier lot concurrent utilise 60 lectures par session, le second 24 après synchronisation. Chaque étudiant fictif alterne catalogue, candidatures et dossier. Les durées HTTP incluent la boucle locale et excluent l’authentification, le préchauffage et le chat NVIDIA.

| Sessions | Lectures HTTP 200 | Médiane en ms | p95 en ms | p99 en ms | Maximum en ms |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 8 | 480 | 10,2 | 14,6 | 17,0 | 22,0 |
| 24 | 1 440 | 23,1 | 36,9 | 45,3 | 59,3 |
| 48 | 2 880 | 44,7 | 75,4 | 99,5 | 182,4 |
| 96 | 2 304 | 73,9 | 128,3 | 149,9 | 213,8 |
| 160 | 3 840 | 126,8 | 232,7 | 281,6 | 375,5 |
| 224 | 5 376 | 179,9 | 315,1 | 372,1 | 541,1 |
| 320 | 7 680 | 250,4 | 443,4 | 545,2 | 754,0 |
| 400 | 9 600 | 338,3 | 749,0 | 1 048,3 | 1 707,2 |

Les 2 400 lectures séquentielles et 33 600 lectures concurrentes ont toutes rendu HTTP 200. La cible locale de 500 ms au p95 a été dépassée à 400 sessions synchronisées. Le client, le serveur et MySQL partageaient la machine. Le PDF ne fixe aucun seuil de charge.

## Assistant Passage

- Les modèles NVIDIA ont renvoyé des embeddings de dimension 2 048 et des sélections de passages. Chroma contient 113 extraits du sujet et des guides du site. L’API de réindexation renvoie 403 pour l’étudiant et 113 passages pour la coordination. Le compteur de demandes a renvoyé 429 à la treizième demande en une minute.
- Les fichiers 3, 5 et 6 contenaient une même valeur. Le fichier 8 a fourni une valeur distincte. Le dialogue et les embeddings ont fonctionné avec les deux identifiants retenus. Une temporisation simulée sur le principal a été suivie de deux vrais appels réussis via le secours. Deux bascules sur 502 figurent également dans les journaux de la première campagne intégrée.
- Une première recherche sur le CV incluait un extrait personnel hors sujet. Une autre sur les notifications omettait le compteur. Le traitement local des questions de compte a corrigé ces cas. Après correction, les 11 questions de contrôle ont obtenu la source attendue ou un refus explicite, avec trois relances chacune. Le test inclut deux questions hors corpus. Les contrôles spécifiques d’injection vérifient le refus et l’absence de source inventée.
- Les cinq contextes de connexion ont reçu une réponse SSE et leurs chiffres autorisés. Le tuteur et le responsable avaient chacun accès à deux conventions dans le jeu synthétique, l’enseignante à sept. Le nombre a été comparé à la liste autorisée. Les réponses documentaires restent extractives et la pertinence dépend de la recherche.
- Les 15 comparaisons avant/après ont les mêmes dimensions. La connexion est identique au pixel près. Sur les 14 vues connectées, les différences se limitent à la zone du lanceur et de son ombre, 88 × 88 px sur ordinateur ou 77 × 73 px sur téléphone. Cette vérification porte sur les vues capturées.

| Dossier avant | Dossier avec le bouton | Assistant ouvert |
| --- | --- | --- |
| ![Avant](assistant/avant-mobile.png) | ![Après](assistant/apres-mobile.png) | ![Réponse citée](assistant/reponse-mobile.png) |

[Vue ordinateur avant](assistant/avant-bureau.png) · [Après](assistant/apres-bureau.png) · [Assistant ouvert](assistant/reponse-bureau.png)
