# StageENSA — Design de l’interface

Le parcours étudiant est organisé comme un dossier de stage. Sa frise affiche l’étape en cours, la prochaine échéance et l’action accessible. Les espaces entreprise, enseignant et coordination utilisent la même navigation, avec des listes de travail adaptées à chaque rôle. Le choix d’une frise contextualisée remplace une grille de compteurs sur l’accueil étudiant et explique à quel moment le dossier passe à l’acteur suivant.

## Identité et composants

Fond gris sauge `#EEF2EF`, papier `#FFFEFA`, encre `#172E32`, sarcelle `#0B6059`, ocre `#8C530C` pour les décisions en attente et prune `#822E48` pour les erreurs. Police système pour l’ensemble des écrans, titres de page à 44 px sur bureau et 32 px sur petit écran, texte à 16 px. Alignement à gauche, chiffres alignés par colonne et gamme d’espacement resserrée pour les listes de travail. L’état a toujours un libellé textuel. Les actions primaires utilisent la sarcelle et les opérations irréversibles demandent un résumé des conséquences.

Le signe **Passage**, choisi pour StageENSA, utilise un S taillé à 45° aux extrémités. Employer la signature horizontale dans l’en-tête et le symbole recadré dans l’onglet. Les variantes d’impression, les tailles minimales et la licence du mot-symbole sont détaillées dans le [kit de marque](docs/ui/logo/kit/README.md).

- **Navigation** avec rôle et année visibles, liens explicites, accès aux notifications, compte et déconnexion. La barre latérale se replie sur écran étroit.
- **Frise de dossier** avec état textuel, échéance, acteur attendu et historique déroulant. Une étape sans action explique la suite du parcours.
- **Liste de travail** avec en-têtes, tri stable et filtres conservés dans l’URL. Sur mobile, les lignes deviennent des fiches. Le catalogue conserve recherche, filtres et pagination.
- **Frise et listes de travail** : une seule étape courante par frise. Les chiffres affichés reprennent la définition métier du serveur (quota RG17, propositions à confirmer, état de préparation d’une soutenance) ; les compteurs distinguent les cas au lieu de les additionner. Sur mobile, la recherche reste visible et les filtres secondaires sont regroupés sous « Filtres » avec le nombre de filtres actifs ; chaque critère appliqué se retire individuellement.
- **Hiérarchie des actions** : une action qui fait avancer le dossier est un bouton (`.action`, `.action.secondary`, `.small` dans les tableaux). Une suppression utilise le contour prune (`.action.danger-ghost`) et passe par un dialogue de confirmation. Les liens « voir tout » portent une flèche (`.more`). Le soulignement est réservé aux liens placés dans une phrase et au survol. Les documents téléchargeables et les exports apparaissent comme des pastilles indiquant le format (`DocLink`, `.doc-link`, PDF ou CSV). Les heures utilisent des espaces insécables (« 10 h 45 ») pour ne pas être coupées.
- **Document** avec type, taille, progression, erreur et téléchargement protégé. Demander confirmation avant remplacement autorisé. Résumé d’erreurs en tête, lien vers le champ et texte près du champ.
- **Résumé de décision** au bon moment, par exemple le choix du PFE et ses annulations, le motif de refus ou le verrouillage d’un PV. Préférer l’affichage adjacent à la décision et utiliser un dialogue accessible pour protéger une action irréversible non isolée.
- **Créneau** avec date, intervalle, salle et trois personnes. Un conflit affiche la salle ou le membre concerné, l’intervalle et une possibilité de corriger et réessayer.

## Parcours et vues

| Rôle | Écrans et actions |
| --- | --- |
| Accès commun | Connexion, inscriptions étudiant et entreprise, profil, centre de notifications. L’entreprise en attente voit son état et garde l’accès à son espace. |
| Étudiant | Dossier → catalogue filtrable → détail de l’offre → candidature avec pièces → suivi/entretien → choix parmi les propositions et résumé des annulations → convention et PDF signé → suivi → rapport final → soutenance et résultat. |
| Entreprise | Offres → brouillon/édition → soumission → file de candidatures → entretien/acceptation/refus → convention et tuteur → rapports et commentaires → évaluation par critères. |
| Enseignant | Étudiants encadrés → fil de rapports → commentaire → jurys assignés → note individuelle et état de validation. |
| Coordinateur | Pilotage par année et filière → file de validations → encadrement et charge → jury et planning → contrôle du PV → exports, historique et paramètres. Année archivée signalée et consultable. |

## États et vérification

- Chargement avec structure du contenu réservée et `aria-busy`. Envoi avec action désactivée le temps de la requête, puis confirmation annoncée.
- Liste vide avec cause et action pertinente, par exemple « Aucune offre pour ces filtres » et « Effacer les filtres ». Fonction indisponible avec prérequis précis, par exemple « Déposez le rapport final pour programmer la soutenance ».
- État concurrent avec donnée rafraîchie et explication concrète, par exemple « Cette salle vient d’être réservée de 10 h à 10 h 45 ». Conserver les valeurs corrigibles du formulaire dès que possible.
- Tester à 360, 768 et 1440 px, au clavier et à 200 % de zoom. Vérifier contrastes, focus visible, annonces d’état et texte de remplacement des graphiques sous forme de tableau. Respecter `prefers-reduced-motion`.

Le [prototype HTML](docs/ui/maquettes.html) utilise des données fictives et montre les espaces des quatre rôles, le catalogue et la planification. Ses onglets, sa recherche et son filtre illustrent un parcours réel dans les données de maquette. Les opérations qui nécessitent l’application restent en aperçu.

Les listes d’étapes et résumés d’erreur reprennent les principes du [GOV.UK Task List](https://design-system.service.gov.uk/components/task-list/) et du [GOV.UK Error Summary](https://design-system.service.gov.uk/components/error-summary/). La cible de validation est [WCAG 2.2 AA](https://www.w3.org/WAI/WCAG22/quickref/).
