# StageENSA — Design de l’interface

Le dossier étudiant commence par la décision à prendre et son échéance. Quand plusieurs entreprises répondent favorablement, le lien « Comparer mes propositions » ouvre une comparaison par date limite. Lors de la première visite, le dossier explique les pièces attendues et propose d’explorer les offres. La frise détaille ensuite le parcours de l’année en cours. Les autres rôles retrouvent les mêmes repères de navigation.

## Identité et composants

Les espaces connectés utilisent un fond sauge clair `#F4F7F6`, des panneaux blancs, du texte `#172E32`, des actions sarcelle `#0B6059` et un fond vert `#104C47` pour la prochaine décision. L’ocre `#8C530C` signale une attente et le prune `#822E48` une erreur. Chaque état porte un libellé. La police DM Sans Variable est servie localement. Le texte courant mesure 16 px et les titres de page s’adaptent de 32 à 42 px. Les icônes Lucide accompagnent des libellés explicites. Une décision irréversible demande une confirmation qui en résume les conséquences.

Le signe **Passage**, choisi pour StageENSA, utilise un S taillé à 45° aux extrémités. Employer la signature horizontale dans l’en-tête et le symbole recadré dans l’onglet. Les variantes d’impression, les tailles minimales et la licence du mot-symbole sont détaillées dans le [kit de marque](docs/ui/logo/kit/README.md).

La connexion et les inscriptions partagent un formulaire sur fond calcaire et une photo encadrée de vert profond. Le campus accompagne la connexion, l’atelier l’inscription étudiante et la scène d’encadrement l’inscription entreprise. Ces trois images générées illustrent des lieux et des personnes fictifs. Sur téléphone, le formulaire précède la photo. Les [ressources de conception](docs/ui/REFONTE-CLAUDE.md#visuels-livrés) précisent les formats et les usages.

- **Navigation** avec barre latérale à partir de 1 024 px. Sur écran étroit, l’en-tête donne accès aux notifications et au menu. La touche Échap ferme ce menu et rend le focus au bouton. Le tuteur arrive sur les conventions et le responsable sur les offres.
- **Frise de dossier** avec état textuel, échéance, acteur attendu et historique déroulant. Une étape sans action explique la suite du parcours.
- **Liste de travail** avec en-têtes, tri stable et filtres conservés dans l’URL. Sur mobile, les lignes deviennent des fiches. Le catalogue conserve recherche, filtres et pagination.
- **Filtres** conservés au retour depuis un détail. Le pilotage transporte l’année et la filière. Le catalogue laisse la recherche visible et regroupe les critères secondaires sur mobile. Les tableaux se transforment en fiches quand leur espace disponible ne dépasse pas 44 rem. Les compteurs distinguent le quota RG17, les propositions à confirmer et la préparation des soutenances.
- **Hiérarchie des actions**. Une action qui fait avancer le dossier est un bouton (`.action`, `.action.secondary`, `.small` dans les tableaux). Une suppression utilise le contour prune (`.action.danger-ghost`) et passe par un dialogue de confirmation. Les liens « voir tout » portent une flèche (`.more`). Le soulignement est réservé aux liens placés dans une phrase et au survol. Les documents téléchargeables et les exports apparaissent comme des pastilles indiquant le format (`DocLink`, `.doc-link`, PDF ou CSV). Les heures utilisent des espaces insécables (« 10 h 45 ») pour ne pas être coupées.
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

## Accès au compte · C1

Les pages de récupération reprennent le panneau gauche et la photographie du campus de la connexion. Sur mobile, la démarche précède la photographie. DM Sans, encre #172e32, vert #0b6059, texte #49605f, papier #ffffff et fond d'accès #f8f7f1. Le lien d'oubli reste près du champ. Un seul champ pour le nouveau mot de passe, avec affichage à la demande et aide en texte. Le serveur décide de la robustesse. Un lien expiré mène à une nouvelle demande. La sécurité est dans Mon profil pour les quatre rôles. Les listes distinguent « Invitation en attente » et « Actif ».
