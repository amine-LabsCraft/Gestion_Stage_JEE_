# StageENSA · Revue du portail ENSA

## Avis

Le parcours étudiant est le meilleur point de départ pour les autres espaces. Il indique la décision, sa date et ses conséquences avant l’historique. Pour l’entreprise et la coordination, l’amélioration la plus utile consiste à rapprocher les pièces et les critères de la décision. Sur téléphone, on peut actuellement voir « Accepter » avant d’avoir vu le CV.

La [connexion ordinateur](ensa/connexion-1440.png) et la [connexion mobile](ensa/connexion-360.png) reprennent les repères de la page de garde fournie. Cette proposition graphique ne constitue pas une homologation de l’école. [Consigne prête à transmettre à Claude Code](PROMPT-CLAUDE-FRONT-ENSA.md).

Les propositions de cette revue ont été traitées le 23 décembre 2026. [Corrections, preuves et limites](RECETTE-FRONT-ENSA.md).

## Ce qui a changé

- Le cadre commun aux cinq écrans publics présente les deux logos sur fond blanc et une seule zone de saisie. Les photos de campus restent archivées, leur chargement a été supprimé.
- Le bleu et le rouge remplacent la sarcelle sur le portail, la signature Passage et les icônes. Le ton ocre garde son sens d’attente. Les petits boutons d’action et liens de documents ont une cible de 44 px sur les écrans étroits.
- Trois recouvrements à 360 px concernaient la nouvelle offre, sa correction et l’ajout d’un tuteur. Sous 1 024 px, le bouton de l’assistant occupe une place dans l’en-tête. Il reste flottant sur grand écran.
- Les raccourcis étudiants sans dossier actif permettent de revenir à « Mon dossier ». Le pilotage propose trois ancres et l’invitation enseignant est joignable depuis le haut de la page mobile.
- Les événements de l’historique passent de 50 à 10 par page par défaut. Le choix 10, 25 ou 50 est enregistré dans l’URL. Les anciens liens paginés gardent la taille 50.

## Lecture des mesures

Référence locale `834b99e` comparée au travail sur `codex/identite-ensa`. Chrome, MySQL de démonstration isolé, 74 comptes fictifs, 28 offres, 71 candidatures et 18 conventions. Les 41 chemins explicites de `frontend/src/App.tsx` incluent le chemin générique, testé via `/inconnue`. Avec la racine, cela donne 42 routes. Les variantes de profil et de données portent le total à 51 cas, observés chacun à 1 440 × 900 et 360 × 810, avant et après. Les deux parcours sans lien chez Atlas ont été ouverts avec les entreprises appropriées.

Les colonnes indiquent la **hauteur totale de la page en pixels CSS à 360 px**, avec un minimum de 810. Une page plus longue peut résulter de cibles tactiles agrandies. Sur Comptes et Pilotage, les raccourcis réduisent le trajet vers une tâche, sans réduire la hauteur du document. Les lignes suivent l’ordre du comparatif local. Les propositions dans la dernière colonne restent à réaliser sauf lorsqu’elles sont signalées comme livrées ou corrigées.

## Prochaines priorités

1. **Décisions** · lire les pièces avant de statuer, distinguer planification et décision, maintenir les confirmations et motifs.
2. **Listes longues** · comptes, conventions et candidatures. Conserver année, filière, recherche, état et sélection au retour. Ne jamais paginer ou filtrer comme si une page partielle constituait la liste complète.
3. **Parcours au clavier** · contextualiser les actions répétées, guider vers un prérequis manquant, confirmer le retour du focus et les messages d’erreur avec un lecteur d’écran.


### Accès et authentification

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 1 | `/connexion` | 952 | 810 | En-tête ENSA et formulaire unique livrés. Garder la récupération et les deux inscriptions distinctes. Vérifier le remplissage automatique réel sur iOS. |
| 2 | `/mot-de-passe-oublie` | 810 | 810 | Même cadre sans photo. Vérifier que la confirmation reste neutre sur l’existence du compte et que le retour est visible. |
| 3 | `/mot-de-passe` | 810 | 810 | Cas visuel du lien manquant. Garder « Demander un nouveau lien ». Pour une panne temporaire, privilégier « Réessayer ». Le parcours d’invitation valide est couvert séparément. |
| 4 | `/inscription/etudiant` | 1103 | 1016 | Le lien entre filière et niveau conditionne les offres. Expliquer cette conséquence près de la sélection. Tester les noms de filières longs. |
| 5 | `/inscription/entreprise` | 1216 | 1162 | Regrouper les champs sous « Entreprise » et « Responsable ». Conserver le message sur la validation avant publication. |

### Étudiant

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 6 | `/` | 1757 | 1761 | Redirection vers le bon accueil. Préserver le retour à la page demandée après authentification. |
| 7 | `/etudiant` | 1757 | 1761 | Bonne priorité donnée aux deux propositions. Éviter de répéter la première échéance sur téléphone en gardant le détail de chaque offre et le risque d’annulation. |
| 8 | `/offres` | 2311 | 2315 | Conserver la recherche visible. Indiquer le nombre de filtres actifs et la position dans les résultats au retour depuis une offre. |
| 9 | `/offres/:id` | 1497 | 1501 | Cas déjà candidat. Garder « Suivre ma candidature ». Pour une nouvelle candidature, vérifier que l’accès au formulaire reste avant le texte long. |
| 10 | `/etudiant/candidatures` | 1778 | 1806 | Associer le nom de l’offre aux deux actions « Confirmer ce stage » pour les lecteurs d’écran. Donner l’échéance et les conséquences dans la confirmation. |
| 11 | `/etudiant/convention` | 810 | 810 | État vide guidé et retour au dossier livrés. Vérifier aussi qu’une convention disponible ouvre le dossier autorisé. |
| 12 | `/etudiant/suivi` | 810 | 810 | L’écran vide portait le titre Convention. Le titre Suivi de stage et le retour au dossier sont maintenant explicites. |
| 13 | `/etudiant/soutenance` | 810 | 810 | Retour au dossier ajouté. Ne jamais promettre une date avant planification. |
| 14 | `/profil` | 1922 | 1930 | Le profil étudiant cumule coordonnées, scolarité, CV et sécurité. Proposer des accès directs sur mobile, sans ajouter de champs aux autres rôles. |
| 15 | `/notifications` | 1648 | 1700 | Garder le filtre non lu en cas d’échec. Rattacher « Ouvrir » et « Marquer comme lu » au titre de chaque notification. |
| 16 | `/inconnue` | 810 | 810 | Message sobre avec retour à l’accueil. Vérifier le clavier et ne pas révéler l’existence d’un dossier hors périmètre. |

### Responsable entreprise

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 17 | `/entreprise` | 1216 | 1225 | La redirection du responsable mène aux offres. Garder le tuteur sur les conventions. |
| 18 | `/entreprise/offres` | 1216 | 1225 | Rendre le compteur de candidatures et le statut de brouillon faciles à distinguer. Ne pas confondre création d’un brouillon et publication. |
| 19 | `/entreprise/offres/:id` | 2717 | 2765 | Sur mobile, la liste des candidats peut repousser les commandes. Séparer clôture et suppression, proposer un accès au bloc des candidatures. |
| 20 | `/entreprise/offres/nouvelle` | 2048 | 2052 | Chevauchement de l’assistant corrigé. Regrouper description, dates et filières. Rendre visibles les contraintes de dates avant envoi. |
| 21 | `/entreprise/candidatures` | 3015 | 3091 | Douze candidatures produisent un écran long. Ajouter une recherche locale nom ou offre uniquement si la liste reçue est complète. Garder l’état dans l’URL. |
| 22 | `/entreprise/candidatures/:id` | 1452 | 1464 | La décision précède le CV sur téléphone. Introduire un accès au dossier avant l’acceptation. Séparer l’entretien de la décision définitive. |
| 23 | `/entreprise/conventions` | 810 | 810 | Distinguer absence réelle et filtres sans résultat. Proposer d’effacer les critères sans perdre l’année active. |
| 24 | `/entreprise/equipe` | 1049 | 1053 | L’assistant masquait une partie du champ e-mail à 360 px. Corrigé. Distinguer invitation en attente et compte actif sans afficher de lien confidentiel. |
| 25 | `/profil` | 810 | 810 | La sécurité est l’action principale. Maintenir le nom et la fonction visibles. Vérifier le retour de focus après changement de mot de passe. |

### Entreprise en attente

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 26 | `/entreprise/offres` | 849 | 846 | L’avis d’attente explique pourquoi la publication n’est pas encore possible. Conserver l’accès aux brouillons. |

### Entreprise avec brouillon

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 27 | `/entreprise/offres` | 950 | 966 | Un brouillon est disponible pour la correction. Distinguer l’action de reprise d’une nouvelle création. |
| 28 | `/entreprise/offres/:id/modifier` | 2048 | 2052 | Contrôlé avec un brouillon réel. L’assistant ne recouvre plus le formulaire. En cas de refus, garder le motif près du champ concerné. |

### Entreprise avec convention

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 29 | `/entreprise/conventions` | 1183 | 1198 | Faire ressortir les dossiers à compléter, conserver la référence et le retour filtré. |
| 30 | `/entreprise/conventions/:id` | 2020 | 2024 | Le bouton de soumission peut précéder le formulaire. Lister les informations manquantes avec des liens vers les champs accessibles au responsable. |

### Tuteur en entreprise

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 31 | `/entreprise/conventions` | 1192 | 1208 | Garder la liste des conventions assignées. L’accès du tuteur aux seuls dossiers autorisés doit rester inchangé. |
| 32 | `/dossiers/:id` | 2733 | 2757 | Rendre les sections Documents, Convention et Rapports accessibles par ancres. Placer le dernier rapport à commenter avant les archives quand le rôle le permet. |
| 33 | `/profil` | 810 | 810 | La sécurité est l’action principale. Maintenir le nom et la fonction visibles. Vérifier le retour de focus après changement de mot de passe. |

### Enseignant

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 34 | `/enseignant` | 1208 | 1224 | Redirection vers les encadrements. Conserver l’année active en revenant d’un dossier. |
| 35 | `/enseignant/encadrements` | 1208 | 1224 | Mettre en avant le dernier dépôt à traiter si le contrat le fournit. Aucun nouveau statut déduit côté client. |
| 36 | `/dossiers/:id` | 3764 | 3840 | Rendre les sections Documents, Convention et Rapports accessibles par ancres. Placer le dernier rapport à commenter avant les archives quand le rôle le permet. |
| 37 | `/enseignant/jurys` | 1064 | 1133 | Conserver le rôle dans le jury et le créneau ensemble. Rendre la saisie de note identifiable par étudiant. |
| 38 | `/enseignant/indisponibilites` | 815 | 819 | Rapprocher le formulaire de l’état vide et maintenir le fuseau Casablanca visible près des dates. Tester les chevauchements. |
| 39 | `/profil` | 810 | 810 | La sécurité est l’action principale. Maintenir le nom et la fonction visibles. Vérifier le retour de focus après changement de mot de passe. |

### Coordination

| N° | Chemin | Avant | Après | Constat et suite proposée |
|---:|---|---:|---:|---|
| 40 | `/coordination` | 3791 | 3879 | Accès directs au placement, à la charge et aux exports livrés. Maintenir les décisions en tête et vérifier les exports de l’année archivée. |
| 41 | `/coordination/validations` | 1438 | 1462 | Plusieurs files partagent la page. Ajouter une navigation Offres, Entreprises, Conventions avec compteurs issus de la réponse, sans changer le périmètre. |
| 42 | `/coordination/offres/:id` | 1607 | 1611 | Sur téléphone, permettre d’aller à la description avant la décision. Rappeler la filière et rendre la justification du refus compréhensible. |
| 43 | `/coordination/conventions` | 3796 | 3865 | Onze dossiers occupent plusieurs écrans. Prioriser référence, nom et état sur mobile. Replier les compléments en préservant tous les détails. |
| 44 | `/coordination/conventions/:id` | 1879 | 1883 | Distinguer validation et affectation. Si une action est bloquée, préciser le prérequis sans inventer une règle. |
| 45 | `/coordination/soutenances` | 2911 | 3032 | Rapprocher les filtres des compteurs de préparation. Prioriser date, salle, état et action accessible sur téléphone. |
| 46 | `/coordination/soutenances/jury/:agreementId` | 1029 | 1033 | Vérifier la sélection par nom et au clavier, le nombre de membres, le rôle du président et les erreurs du serveur. Ne pas modifier les règles du jury. |
| 47 | `/soutenances/:id` | 1767 | 1795 | Conserver les membres et leurs rôles à proximité du créneau. Distinguer rectification et procès-verbal. Protéger les notes en fonction du rôle. |
| 48 | `/coordination/comptes` | 6049 | 6274 | Le formulaire suivait vingt lignes sur mobile. Un lien mène maintenant au formulaire et déplace le focus. Prochain gain proposé, afficher 10 comptes par page à la demande. |
| 49 | `/coordination/annees` | 3389 | 3446 | Séparer réglages courants et années antérieures. Afficher les unités à côté des valeurs. Expliciter les conséquences de l’ouverture d’une année. |
| 50 | `/coordination/historique` | 11229 | 2868 | Pagination 10, 25 ou 50 livrée. Conserver les anciens liens à 50. Ajouter des libellés lisibles à côté des codes exacts sans supprimer le filtre technique. |
| 51 | `/profil` | 810 | 810 | La sécurité est l’action principale. Maintenir le nom et la fonction visibles. Vérifier le retour de focus après changement de mot de passe. |

## Contrôles réalisés

| Vérification | Résultat |
|---|---|
| Préparation | Copie isolée de la révision de référence, nouvelle base MySQL et Mailpit réservés aux tests. Aucune écriture de recette sur l’instance habituelle. |
| ESLint, TypeScript, Prettier | Succès. 15 fichiers contrôlés par le script de formatage. |
| Vitest | 26 tests réussis dans 7 fichiers. |
| Construction Vite et size-limit | Succès. 128,04 kB compressés mesurés par size-limit pour un plafond de 200 kB. Les logos JPEG sont servis séparément. |
| Playwright Chrome | 44 tests réussis avec écritures sur la démo, invitation et Mailpit, captures et préférences de couleur, dont 10 nouveaux tests dans `frontend/e2e/identite.spec.ts`. La réponse d’erreur de saisie est simulée dans le test clavier. |
| Vérifications complémentaires | Les 10 tests de la nouvelle suite ont aussi réussi sous Microsoft Edge. Les 5 écrans publics ont passé les contrôles de largeur et axe en émulation tactile Chrome à 390 et 1 024 px, avec activation tactile du bouton de visibilité du mot de passe sur la connexion. |
| Revue de navigation | 102 vues finales. Aucune violation remontée par axe avec les balises WCAG 2 A/AA, 2.1 A/AA et 2.2 AA. Aucun débordement horizontal de page ou recouvrement détecté entre le lanceur et les liens, boutons, champs input ou select de la zone principale aux positions contrôlées. |
| Comparatif | 204 images vérifiées dans Chrome. Les autres captures restent locales, séparées du dépôt. |
| Revue d’interface | Contrôle statique Impeccable et inspection dans Chrome. Le repère de rubrique active utilise une icône rouge, un fond bleu clair et un libellé renforcé. |

## Limites

Cette revue couvre les routes et états rencontrés avec la démo. Elle ne certifie ni toutes les transitions possibles ni la conformité WCAG. La largeur de 720 px de la suite existante simule la place disponible à 200 % sur un écran de 1 440 px. Un vrai zoom navigateur et une vérification NVDA ou VoiceOver restent utiles. Safari, Firefox et un téléphone physique restent à valider. Le thème reste clair même si le système préfère le sombre. L’ouverture et la fermeture du dialogue de l’assistant sont testées. Les réponses NVIDIA et la suite Maven complète ne sont pas incluses dans ce lot d’interface.
