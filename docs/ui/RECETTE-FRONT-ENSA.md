# Recette du portail ENSA · 23 décembre 2026

Suite de l’[audit](AUDIT-FRONT-ENSA.md), sur la branche `codex/identite-ensa`, travail non validé dans Git. L’identité ENSA et les changements déjà présents sont conservés. Aucun changement du backend, des rôles, des migrations ou des contrats.

Environnement : API construite depuis `834b99e`, MySQL 8.4 et Mailpit jetables, 74 comptes fictifs, Chrome. L’instance de travail n’a reçu aucune écriture.

## Défaut trouvé pendant la recette

Une candidature « En examen » proposait « Accepter » et « Refuser ». Le serveur refusait l’action (RG18 : l’entretien est obligatoire). L’écran propose maintenant de fixer l’entretien, puis d’accepter ou de refuser.

## Trois tâches, téléphone 360 × 800

Mesures d’un robot jouant les mêmes gestes sur les deux versions. Aucun utilisateur n’a été observé.

| Tâche | Gestes avant → après | Constat |
|---|---|---|
| Lire le CV avant de répondre | 1 → 1 | CV à 1 214 px, après l’entretien, 458 px à faire défiler. Il est maintenant à 398 px, visible sans défilement, avant l’entretien et la réponse. |
| Inviter un enseignant | 3 → 3 | Page de 6 274 à 3 870 px. Sur un réseau lent, la liste repoussait le formulaire hors de l’écran : corrigé. |
| Trouver une convention à valider | 2 → 2 | Contenu de la convention de 1 336 à 478 px. Le bouton « Valider » passe de 687 à 1 350 px, volontairement après le contenu, avec un accès direct en haut. |

Le temps d’exécution du robot est équivalent dans les deux versions. Il ne mesure pas l’effort d’une personne.

## Écrans

37 cas corrigés, 14 conservés. Hauteurs en pixels CSS à 360 px. Certaines pages s’allongent parce que des groupes, des accès directs ou des explications ont été ajoutés. « Inspection » : vu dans Chrome, sans test automatique propre à la correction.

| N° | Chemin | Avant | Après | Correction ou raison de conserver | Fichier (`src/features/`) | Preuve | État |
|---:|---|---:|---:|---|---|---|---|
| 1 | `/connexion` | 810 | 810 | Deux logos, un formulaire, récupération visible. | — | identite | Conservé |
| 2 | `/mot-de-passe-oublie` | 810 | 810 | Réponse neutre sur l’existence du compte. | — | inspection | Conservé |
| 3 | `/mot-de-passe` | 810 | 810 | « Demander un nouveau lien » reste l’issue. | — | lot0-visuel | Conservé |
| 4 | `/inscription/etudiant` | 1016 | 1037 | Conséquence de la filière et du niveau expliquée près du choix. | `auth/Register.tsx` | ecritures | Corrigé |
| 5 | `/inscription/entreprise` | 1162 | 1310 | Champs regroupés sous « Entreprise » et « Responsable du compte ». | `auth/Register.tsx` | ecritures | Corrigé |
| 6 | `/` | 1761 | 1761 | Redirection inchangée. | — | parcours | Conservé |
| 7 | `/etudiant` | 1761 | 1761 | Priorité conservée ; un intitulé très long ne déborde plus. | `styles.css` | decisions (simulé) | Corrigé |
| 8 | `/offres` | 2315 | 2315 | Écran déjà clair. Position au retour d’une offre non modifiée. | — | parcours | Conservé |
| 9 | `/offres/12` | 1501 | 1501 | Le raccourci vers la candidature garde le retour à la liste. | `student/OfferView.tsx` | ecritures | Corrigé |
| 10 | `/etudiant/candidatures` | 1806 | 1806 | Chaque bouton est relié au titre de l’offre ; l’échéance figure dans la confirmation. | `student/Applications.tsx` | decisions | Corrigé |
| 11 | `/etudiant/convention` | 810 | 810 | État vide guidé. | — | identite | Conservé |
| 12 | `/etudiant/suivi` | 810 | 810 | État vide guidé. | — | identite | Conservé |
| 13 | `/etudiant/soutenance` | 810 | 810 | Aucune date promise. | — | identite | Conservé |
| 14 | `/profil` | 1930 | 1990 | Accès directs Coordonnées, CV, Sécurité. | `student/Profile.tsx` | ecritures | Corrigé |
| 15 | `/notifications` | 1700 | 1700 | Actions reliées au titre ; le focus reste sur la notification lue. | `common/Notifications.tsx` | decisions (simulé) | Corrigé |
| 16 | `/inconnue` | 810 | 810 | Message sobre. | — | inspection | Conservé |
| 17 | `/entreprise` | 1225 | 1225 | Lien « Reprendre le brouillon » ou « Corriger l’offre », distinct de la création. | `company/CompanyOffers.tsx` | inspection | Corrigé |
| 18 | `/entreprise/offres` | 1225 | 1225 | Lien « Reprendre le brouillon » ou « Corriger l’offre », distinct de la création. | `company/CompanyOffers.tsx` | inspection | Corrigé |
| 19 | `/entreprise/offres/23` | 2765 | 2922 | Accès directs ; suppression séparée de la clôture avec sa conséquence (RG14). | `company/CompanyOffer.tsx` | ecritures | Corrigé |
| 20 | `/entreprise/offres/nouvelle` | 2052 | 2318 | Quatre groupes de champs ; erreur de filière affichée ; « L’enregistrement ne publie rien ». | `company/OfferForm.tsx` | ecritures | Corrigé |
| 21 | `/entreprise/candidatures` | 3091 | 2836 | Recherche par candidat ou offre sans tenir compte des accents, critères dans l’adresse, état en deuxième position. | `company/CompanyApplications.tsx` | decisions | Corrigé |
| 22 | `/entreprise/candidatures/23` | 1488 | 1639 | CV et dossier avant la décision. Entretien séparé. « Accepter » et « Refuser » n’apparaissent qu’après l’entretien (RG18). | `company/CompanyApplications.tsx` | decisions, ecritures | Corrigé |
| 23 | `/entreprise/conventions` | 810 | 810 | Liste vide et filtre sans résultat distingués. | `agreements/AgreementList.tsx` | decisions | Corrigé |
| 24 | `/entreprise/equipe` | 1053 | 1133 | « Compte actif » ou « Invitation en attente ». Ce second libellé n’était pas présent dans la base au moment de l’inspection. | `company/Members.tsx` | inspection | Corrigé |
| 25 | `/profil` | 810 | 810 | Sécurité en action principale. | — | inspection | Conservé |
| 26 | `/entreprise/offres` | 846 | 914 | L’avis précise que les brouillons restent possibles. | `company/CompanyOffers.tsx` | ecritures | Corrigé |
| 27 | `/entreprise/offres` | 846 | 914 | Lien direct de reprise. | `company/CompanyOffers.tsx` | inspection | Corrigé |
| 28 | `/entreprise/offres/4/modifier` | 2052 | 2318 | Le motif du refus s’affiche en tête du formulaire. | `company/OfferForm.tsx` | inspection | Corrigé |
| 29 | `/entreprise/conventions` | 1198 | 1115 | État en deuxième position, retour avec les mêmes critères. | `agreements/AgreementList.tsx` | decisions | Corrigé |
| 30 | `/entreprise/conventions/13` | 2024 | 2287 | Convention puis formulaire, puis soumission. Chaque information manquante mène à son champ. | `agreements/AgreementDetail.tsx` | decisions | Corrigé |
| 31 | `/entreprise/conventions` | 1208 | 1113 | Liste plus compacte. | `agreements/AgreementList.tsx` | inspection | Corrigé |
| 32 | `/dossiers/12` | 2757 | 2937 | Accès aux rubriques, lien vers le dernier dépôt à commenter. | `agreements/AgreementDetail.tsx` | ecritures | Corrigé |
| 33 | `/profil` | 810 | 810 | Sécurité en action principale. | — | inspection | Conservé |
| 34 | `/enseignant` | 1224 | 1113 | Liste plus compacte. Aucun statut déduit côté navigateur. | `agreements/AgreementList.tsx` | parcours | Corrigé |
| 35 | `/enseignant/encadrements` | 1224 | 1113 | Liste plus compacte. Aucun statut déduit côté navigateur. | `agreements/AgreementList.tsx` | parcours | Corrigé |
| 36 | `/dossiers/8` | 3840 | 3591 | Dernier rapport signalé ; commentaires des anciens rapports repliés. | `agreements/AgreementDetail.tsx` | ecritures | Corrigé |
| 37 | `/enseignant/jurys` | 1133 | 1133 | État et créneau en premier ; « Saisir ma note » reliée à l’étudiant. | `defenses/DefenseList.tsx` | parcours | Corrigé |
| 38 | `/enseignant/indisponibilites` | 819 | 819 | Fuseau visible près des dates. | — | inspection | Conservé |
| 39 | `/profil` | 810 | 810 | Sécurité en action principale. | — | inspection | Conservé |
| 40 | `/coordination` | 3879 | 3890 | Totaux par file avec lien direct. | `coordination/Dashboard.tsx` | identite | Corrigé |
| 41 | `/coordination/validations` | 1462 | 1520 | Accès Offres, Entreprises, Conventions avec totaux ; motif relié à son entreprise. | `coordination/Validations.tsx` | decisions | Corrigé |
| 42 | `/coordination/offres/20` | 1611 | 1702 | Description avant la décision, filières concernées rappelées, formulaire masqué si la décision est déjà prise. | `coordination/Validations.tsx` | decisions, ecritures | Corrigé |
| 43 | `/coordination/conventions` | 3865 | 3413 | Référence, nom et état en premier ; « Effacer les critères » garde la filière et l’année. | `agreements/AgreementList.tsx` | decisions | Corrigé |
| 44 | `/coordination/conventions/14` | 1883 | 2188 | Convention avant validation ; encadrement dans son propre bloc. | `agreements/AgreementDetail.tsx` | decisions | Corrigé |
| 45 | `/coordination/soutenances` | 3032 | 3032 | État et créneau en premier. | `defenses/DefenseList.tsx` | parcours | Corrigé |
| 46 | `/coordination/soutenances/jury/11` | 1033 | 1101 | Membres choisis, président et étape suivante annoncés. Règles du jury inchangées. | `defenses/JuryForm.tsx` | decisions | Corrigé |
| 47 | `/soutenances/7` | 1795 | 1901 | Accès aux rubriques. Notes et procès-verbal inchangés. | `defenses/DefenseDetail.tsx` | inspection | Corrigé |
| 48 | `/coordination/comptes` | 6274 | 3870 | 10 comptes par défaut, choix 10, 20 ou 50 dans l’adresse ; le formulaire reste atteint si la liste arrive en retard. | `coordination/Accounts.tsx`, `components/ui.tsx` | decisions, ecritures | Corrigé |
| 49 | `/coordination/annees` | 3446 | 3716 | Unités près des valeurs ; l’erreur mène au bon champ. | `coordination/Years.tsx` | decisions (simulé) | Corrigé |
| 50 | `/coordination/historique` | 2868 | 2934 | Libellés français, code exact conservé. | `coordination/Audit.tsx` | decisions, identite | Corrigé |
| 51 | `/profil` | 810 | 810 | Sécurité en action principale. | — | inspection | Conservé |

## Vérifications

| Contrôle | Résultat |
|---|---|
| `npm run lint`, `typecheck`, `format:check`, `git diff --check` | Succès, 37 fichiers contrôlés par Prettier |
| `npm test` | 31 réussis, 0 échec, 8 fichiers |
| `npm run build`, `size-limit` | Succès, 132,67 kB compressés pour un plafond de 200 kB |
| `npx playwright test`, en cinq lancements | 63 réussis, 0 échec, 0 ignoré : lecture 31 + 19 + 4, écritures 8, captures 1. Base remise à neuf avant les écritures et avant les captures. |
| Largeurs 320, 360, 390, 768, 1 024, 1 366 et 1 440 px | 51 cas par largeur : aucun débordement de page, un seul h1, aucune cible de moins de 44 px sur téléphone. 390 px a été contrôlé avant les derniers ajustements de style. |
| axe, WCAG 2.0 à 2.2 A et AA | 102 vues à 360 et 1 366 px, aucune violation |
| Zoom réel de Chrome à 200 %, fenêtre 1 366 × 768 | 18 écrans, aucun débordement |
| Textes de 100 lettres sans espace (simulés) | 102 vues à 320 et 1 366 px, aucun débordement après correction de quatre écrans |

[`decisions.spec.ts`](../../frontend/e2e/decisions.spec.ts) vérifie qu’une décision annulée n’envoie rien, que la saisie reste après une erreur, que le retour garde les critères, ainsi que le conflit, la session expirée, l’année archivée et le clavier.

**Simulé dans ces tests :** réponses d’erreur 400, 401, 409 et 503, retard de la liste, textes longs, candidature à l’étape « Entretien » et marquage d’une notification. Les parcours de `ecritures.spec.ts` écrivent réellement dans la base de démonstration.

## Limites

- `/stageensa-ui` ne peut être lancé que par l’utilisateur. Il n’a pas été exécuté. UI/UX Pro Max, Taste Skill et Impeccable ne sont pas installés ici. La revue suit la mission, `PRODUCT.md` et `DESIGN.md`.
- Aucun essai avec un lecteur d’écran, un téléphone réel, Safari ou Firefox. axe ne prouve pas la conformité WCAG.
- Les réponses de l’assistant n’ont pas été testées. Seuls l’ouverture, la fermeture, le clavier et sa position l’ont été.
- Le mode sombre n’existe pas et n’a pas été validé.
- F1.5, D09 et D11 restent réservées à l’encadrant.

## Améliorations restantes

1. Faire réaliser les trois tâches par des personnes de chaque profil, avec un lecteur d’écran pour l’une d’elles.
2. Garder la position dans le catalogue au retour d’une offre.
3. Raccourcir le pilotage et l’historique sur téléphone, encore longs de 3 890 et 2 934 px.
