# StageENSA — Design de l’interface

Le dossier étudiant commence par la décision à prendre et son échéance. Quand plusieurs entreprises répondent favorablement, le lien « Comparer mes propositions » ouvre une comparaison par date limite. Lors de la première visite, le dossier explique les pièces attendues et propose d’explorer les offres. La frise détaille ensuite le parcours de l’année en cours. Les autres rôles retrouvent les mêmes repères de navigation.

## Identité et composants

Le portail reprend la hiérarchie de la page de garde fournie par l’étudiant. Le bleu marine `#0D3554` identifie l’établissement et la prochaine décision. Le bleu `#064B91` désigne les actions, le rouge `#CF142B` souligne le titre public et repère l’icône de la rubrique active. Les erreurs et suppressions utilisent `#AC1835`, les attentes `#8C530C`. Garder un libellé textuel pour chaque état. Poser des panneaux blancs sur le fond `#F3F6FB`, avec encre `#102E4B` et texte secondaire `#475D74`. DM Sans Variable est servie localement. Le texte courant mesure 16 px et les titres des espaces connectés s’adaptent de 32 à 42 px. Les icônes Lucide accompagnent des libellés explicites. Une décision irréversible demande une confirmation qui en résume les conséquences.

Le signe **Passage**, choisi pour StageENSA, utilise un S taillé à 45° aux extrémités. Employer la signature horizontale dans l’en-tête et le symbole recadré dans l’onglet. Les variantes d’impression, les tailles minimales et la licence du mot-symbole sont détaillées dans le [kit de marque](docs/ui/logo/kit/README.md).

La connexion, les inscriptions et les pages liées au mot de passe partagent un en-tête blanc. Placer `universite.jpeg` à gauche et `ensa.jpeg` à droite sans déformation ni recoloration. Au centre, composer « Université Sultan Moulay Slimane » en DM Sans et « ENSA Khouribga » en Georgia. Ces noms rendent superflue la répétition des logos par le lecteur d’écran. Un seul panneau accueille le formulaire, sur 504 px maximum pour la connexion et 672 px pour les inscriptions. Les titres d’accès sont en Georgia surmontant un filet rouge court. Le motif géométrique est décoratif et disparaît jusqu’à 640 px. Pas de photographie. Passage signe le pied de page. [Aperçu ordinateur](docs/ui/ensa/connexion-1440.png) et [aperçu mobile](docs/ui/ensa/connexion-360.png).

- **Navigation** avec barre latérale à partir de 1 024 px. Sur écran étroit, l’en-tête donne accès aux notifications et au menu. La touche Échap ferme ce menu et rend le focus au bouton. Le tuteur arrive sur les conventions et le responsable sur les offres. Sous 1 024 px, l’assistant rejoint l’en-tête pour préserver les champs. Sur ordinateur, il flotte en bas à droite.
- **Frise de dossier** avec état textuel, échéance, acteur attendu et historique déroulant. Une étape sans action explique la suite du parcours.
- **Liste de travail** avec en-têtes, tri stable et filtres conservés dans l’URL. Sur mobile, les lignes deviennent des fiches. Le catalogue conserve recherche, filtres et pagination.
- **Filtres** conservés au retour depuis un détail. Le pilotage transporte l’année et la filière. Le catalogue laisse la recherche visible et regroupe les critères secondaires sur mobile. Les tableaux se transforment en fiches quand leur espace disponible ne dépasse pas 44 rem. Les compteurs distinguent le quota RG17, les propositions à confirmer et la préparation des soutenances.
- **Lecture avant décision**. L’ordre du DOM place le dossier et ses pièces avant la réponse. `SectionLinks` et `JumpLink` donnent un accès direct aux rubriques sans modifier l’adresse, ce qui conserve le retour à la liste filtrée. `Pager` et `OptionsError` sont les composants communs pour la pagination et l’échec d’une liste de choix.
- **Hiérarchie des actions**. Une action qui fait avancer le dossier est un bouton (`.action`, `.action.secondary`, `.small` dans les tableaux). Une suppression utilise le contour rouge (`.action.danger-ghost`) et passe par un dialogue de confirmation. Les liens « voir tout » portent une flèche (`.more`). Le soulignement est réservé aux liens placés dans une phrase et au survol. Les documents téléchargeables et les exports apparaissent comme des pastilles indiquant le format (`DocLink`, `.doc-link`, PDF ou CSV). Les heures utilisent des espaces insécables (« 10 h 45 ») pour ne pas être coupées.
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

Les [constats par écran](docs/ui/AUDIT-FRONT-ENSA.md) et les captures de connexion font référence pour ce lot. Les anciennes maquettes, le kit historique et les photos conservent la trace de la conception antérieure. Le [prototype HTML](docs/ui/maquettes.html) utilise des données fictives et montre les espaces des quatre rôles, le catalogue et la planification. Ses onglets, sa recherche et son filtre illustrent un parcours réel dans les données de maquette. Les opérations qui nécessitent l’application restent en aperçu.

Les listes d’étapes et résumés d’erreur reprennent les principes du [GOV.UK Task List](https://design-system.service.gov.uk/components/task-list/) et du [GOV.UK Error Summary](https://design-system.service.gov.uk/components/error-summary/). La cible de validation est [WCAG 2.2 AA](https://www.w3.org/WAI/WCAG22/quickref/).

## Accès au compte · C1

Le lien d’oubli reste près du champ. Un seul champ pour le nouveau mot de passe, avec affichage à la demande et aide en texte. Le serveur décide de la robustesse. Un lien expiré mène à une nouvelle demande. La sécurité est dans Mon profil pour les quatre rôles. Les listes distinguent « Invitation en attente » et « Actif ».
