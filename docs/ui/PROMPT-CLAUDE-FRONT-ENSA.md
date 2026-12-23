# Mission Claude Code · Finaliser l’interface StageENSA

Tu interviens comme ingénieur frontend senior et designer produit sur **StageENSA**, portail de stages et PFE de l’ENSA Khouribga. Travaille dans le dossier local ouvert, sur les modifications présentes. Livre du code React opérationnel et prouve son fonctionnement dans un navigateur. Réponds en français.

## 1. Commencer par le produit réel

1. Exécute `git status --short --branch`, `git diff --stat` et examine les fichiers non suivis pertinents. La première passe graphique bleue et rouge existe déjà sur la branche locale `codex/identite-ensa`. Les nouveaux logos, la feuille de style, les tests et la présente consigne peuvent être non commités. Préserve-les. Ne reclone pas le dépôt et ne rétablis pas une version verte. Aucun reset, nettoyage global, push ou publication.
2. Lis `CLAUDE.md`, `PRODUCT.md`, `DESIGN.md`, `TESTING.md`, `docs/TRACABILITE.md`, `frontend/src/App.tsx`, `docs/ui/AUDIT-FRONT-ENSA.md` et les parties utiles de `Projet_JEE_StageENSA.pdf`. Les **51 cas** de l’audit sont ta liste de revue. Ils incluent 42 routes avec les redirections, les détails paramétrés et la page inconnue. Les limites du PDF, les décisions existantes et les règles métier priment. F1.5, D09 et D11 restent réservées à l’encadrant.
3. Utilise `/stageensa-ui` si cette commande est disponible. Sinon lis `.claude/skills/stageensa-ui/SKILL.md` et `docs/ui/SKILLS.md`. Utilise **UI/UX Pro Max** pour les formulaires, tableaux mobiles et parcours clavier, **Taste Skill** pour la hiérarchie et le texte, **Impeccable** pour la critique puis la vérification technique. Si un outil manque, applique les critères ci-dessous et indique ce qui a réellement été exécuté. Aucune installation globale nécessaire. N’envoie ni fichiers privés ni captures vers un service distant.
4. Vérifie l’instance locale depuis PowerShell avec `.\docs\start-stageensa.ps1 -Status`. Utilise l’instance déjà disponible pour une inspection sans écriture, sinon le lancement ordinaire est `.\docs\start-stageensa.ps1 -HideAccounts`. Réserve les écritures à une autre instance jetable avec sa propre base de démo, ses ports, son Mailpit et ses fichiers. Le seed efface les données de la base visée. Ne le lance jamais sur la base de travail. Ne lis ni n’affiche le contenu de `compte.txt`, des fichiers de clés ou de `.env`.
5. Consulte le vrai rendu avant de modifier. Fais des captures de référence par rôle avec les mêmes données, résolutions et états que tes captures finales. Commence par trois tâches chronométrables, par exemple retrouver le CV avant une décision, inviter un enseignant et trouver une convention en attente. Note les étapes et obstacles réels. N’invente aucune observation d’utilisateur.

**Reste dans le frontend.** Conserve React 19, TypeScript, Vite 8, React Router, Lucide et les composants du dépôt. Ne change ni endpoints, ni contrats, ni rôles, ni migrations, ni données, ni règles de sécurité. Conserve les autorisations serveur, les décisions par filière, les années archivées en lecture seule, les échéances, les invitations et les confirmations. Si une donnée manque, décris le besoin à part et avance sur les autres tâches. Ne fabrique aucun statut ou droit.

## 2. Direction visuelle à conserver

Ouvre les captures `docs/ui/ensa/connexion-1440.png` et `docs/ui/ensa/connexion-360.png`. Si elle est accessible localement, compare aussi la page de garde fournie par le binôme (fichier local non publié). Les anciennes maquettes photographiques et vertes sont historiques.

- **Accès public** — en-tête blanc, filet supérieur marine, université à gauche, ENSA à droite. Utilise les fichiers locaux `frontend/public/universite.jpeg` et `frontend/public/ensa.jpeg` en proportions naturelles. Au centre, « Université Sultan Moulay Slimane » puis « ENSA Khouribga ». Les logos sont déjà accompagnés du nom en texte. Ne les redessine pas. Ne prétends pas que le service est homologué par l’école.
- **Connexion** — garder la composition centrée existante, titre en Georgia, filet rouge court, un seul formulaire, libellés visibles, mot de passe affichable au clavier, oubli près du champ, grand bouton « Se connecter », deux inscriptions explicites. Préserver la connexion au clavier, le remplissage automatique, le retour à la route demandée, la session expirée et les erreurs. Pas de photo, diaporama, compteur décoratif, faux contact ni diffusion de comptes de démo.
- **Couleurs** — employer les variables de `frontend/src/styles.css`. Bleu action `#064B91`, marine `#0D3554`, accent rouge `#CF142B`, erreur `#AC1835`, texte `#102E4B`, secondaire `#475D74`, fond `#F3F6FB`. Le rouge reste ponctuel. Garder l’ocre pour l’attente et les couleurs d’origine des logos. Associer texte et couleur pour tous les états.
- **Espaces connectés** — DM Sans locale, navigation latérale dès 1 024 px. Sous ce seuil, conserver le menu, la cloche et l’assistant dans l’en-tête. Garder l’assistant flottant sur ordinateur. Ne pas ajouter une deuxième barre de navigation ni l’en-tête complet de la connexion sur chaque écran. Garder les termes employés par l’école.
- **Densité** — une action prioritaire par bloc de décision et des actions distinctes pour les refus ou suppressions. Espacements réguliers de 8, 12, 16, 24 et 32 px selon la hiérarchie. Pas de cartes imbriquées sans besoin, d’effets de verre ou de grandes zones décoratives. Un tableau doit rester rapide à comparer sur ordinateur. Sur mobile, afficher d’abord identité, état, échéance et prochaine action. Ne masquer aucune information nécessaire à la décision.

## 3. Ordre d’implémentation

Pour chaque écran, écris une courte réponse aux questions suivantes avant de toucher au code. **Qui agit ? Quelle information faut-il lire avant de décider ? Quelle est la prochaine action ? Qu’est-ce qui la bloque ? Comment revient-on à la liste sans perdre le contexte ?** Corrige les défauts reproductibles. Si une page fonctionne déjà bien, documente ce que tu conserves. Travaille par petits lots fonctionnels et joue les tests ciblés après chacun.

### A · Décider en connaissance de cause

- **Entreprise** · `features/company/CompanyApplications.tsx`, `CompanyOffer.tsx`, `OfferForm.tsx` et `Members.tsx`. À 360 px, la décision peut apparaître avant le CV. Donner accès au candidat et aux pièces depuis le début de la fiche avant la décision, avec un ordre de lecture et de tabulation cohérent. Séparer planification d’entretien et décision finale. Garder le fuseau de Casablanca. Rendre un refus compréhensible et conserver les saisies après échec. Distinguer brouillon, soumission et publication. Un compte en attente doit comprendre ce qu’il peut faire. Ne proposer au tuteur que ses actions autorisées.
- **Conventions et coordination** · `features/agreements/AgreementDetail.tsx`, `features/coordination/Validations.tsx`. Résumer les prérequis déjà connus avant soumission. Associer chaque motif de refus à l’objet correspondant. Laisser examiner la description d’une offre, les dates et les pièces avant d’approuver. Distinguer validation et affectation de l’encadrant. Aucun bouton mort ou nouvelle validation métier locale.
- **Étudiant** · `features/student/Dossier.tsx`, `Applications.tsx`, `OfferView.tsx`. Conserver la priorité à l’échéance la plus proche. Lorsque deux offres sont acceptées, distinguer les actions au lecteur d’écran avec le titre de l’offre, par exemple via `aria-describedby`. Conserver les libellés visibles recherchés par les tests, la confirmation et ses conséquences. Tester aussi le premier dossier, le retrait et les cas sans convention. Garder les raccourcis de retour récemment ajoutés.

**Preuve attendue** — parcours mobile et clavier complet depuis la liste filtrée vers une pièce, puis retour, décision annulée et erreur simulée. Prouver qu’aucune écriture ne part lors d’une annulation.

### B · Retrouver un dossier et reprendre son travail

- **Comptes** · `features/coordination/Accounts.tsx`. La page fait 6 274 px à 360 px dans l’audit. Garder l’ancre d’invitation. Proposer une taille de page plus courte en utilisant les paramètres serveur existants, sans casser les liens historiques à 20 lignes ni perdre les filtres. Reprendre les bonnes idées de `Audit.tsx`, avec taille explicite, page remise à zéro quand le filtre change et focus sur les résultats après pagination.
- **Conventions et candidatures** · `features/agreements/AgreementList.tsx` et `features/company/CompanyApplications.tsx`. Distinguer « aucun résultat pour ces critères » d’une vraie liste vide. Permettre d’effacer les critères pertinents, préserver l’année et la filière. Réduire les répétitions sur téléphone. Une recherche locale est acceptable uniquement sur une liste complète. Tester une recherche accentuée, un retour depuis un détail et une année archivée.
- **Pilotage et validations** · `features/coordination/Dashboard.tsx`, `Validations.tsx`, `Years.tsx`, `Audit.tsx`. Préserver les accès directs déjà présents. Rendre visibles les catégories en attente et leurs totaux si disponibles. Conserver le code technique d’audit, compléter les codes connus par du français lisible et garder un repli pour les codes inconnus. Une unité doit rester associée à chaque paramètre. Ne pas changer l’ouverture ou l’archivage d’une année.
- **Encadrement et soutenances** · `features/agreements/AgreementDetail.tsx` et `features/defenses/`. Donner un accès direct aux rapports et pièces disponibles. Un enseignant doit repérer le dernier dépôt à commenter. Pour les jurys, rendre explicites les membres sélectionnés, la présidence et la prochaine action. Conserver les motifs d’indisponibilité, le créneau, la salle, les notes et le procès-verbal dans les limites du rôle. Ne change aucun calcul.

**Preuve attendue** — montrer le retour depuis un détail avec les mêmes critères, le passage entre pages au clavier et le maintien des actions sur petit écran. Comparer nombre d’étapes, hauteur ou position de la cible selon le problème.

### C · Cohérence et accessibilité

- Vérifier les cinq routes publiques et tous les profils, y compris le tuteur et l’entreprise en attente. Pour l’inscription entreprise, grouper société et responsable avec des légendes utiles. Conserver la visibilité des exigences de mot de passe et chaque libellé programmatique.
- Sur le profil étudiant, faciliter l’accès au CV et à la sécurité. Dans `features/common/Notifications.tsx`, rendre les actions répétées identifiables et garder les filtres après réessai. Tester le menu, Échap, les dialogues et le retour du focus.
- Pour les composants communs, privilégier `components/ui.tsx`, `components/Layout.tsx`, `features/auth/Access.tsx`, `features/auth/login.css` et les variables existantes. Les chemins courts sont relatifs à `frontend/src/`. Ne réécris pas tout le CSS pour un changement local.
- Tester chargement, vide, succès, erreurs de champ, panne temporaire, session expirée, conflit serveur et lecture seule quand ces états s’appliquent. Une erreur aide à corriger et reste lisible sans couleur. Respecter les préférences de mouvement réduit.

## 4. Vérification obligatoire

Lance les commandes en PowerShell depuis le dépôt, dans une copie de travail où les dépendances verrouillées sont installées. Si nécessaire, fais `npm ci` dans la copie isolée avant de démarrer Vite. Ne remplace pas les dépendances d’un serveur déjà ouvert.

```powershell
Push-Location frontend
try {
  foreach ($script in 'lint','typecheck','format:check','test','build','size-limit') {
    npm run $script
    if ($LASTEXITCODE -ne 0) { throw "Échec de $script" }
  }
} finally { Pop-Location }
git diff --check
```

Pour le navigateur, configure d’abord une instance de recette indépendante. Les ports ci-dessous sont un exemple à reprendre uniquement s’ils sont libres. Démarre le frontend de recette avec `STAGEENSA_API=http://127.0.0.1:8089` et `npm run dev -- --host 127.0.0.1 --port 5189 --strictPort` depuis son dossier frontend. Vérifie que le proxy rejoint exclusivement la base jetable et que Mailpit est celui de la recette. Le mot de passe fictif de cette base doit être injecté dans le processus via `STAGEENSA_DEMO_PASSWORD`. Aucune valeur dans Git, les captures ou les journaux.

```powershell
# Dans un terminal de recette réservé à cette instance jetable
$env:STAGEENSA_E2E_URL = 'http://127.0.0.1:5189'
$env:STAGEENSA_MAILPIT_API = 'http://127.0.0.1:8029'
$env:STAGEENSA_BROWSER = 'chrome'
if (-not $env:STAGEENSA_DEMO_PASSWORD) { throw 'Secret de démo manquant' }
$preuves = Join-Path $env:TEMP ('stageensa-ui-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $preuves | Out-Null
Push-Location frontend
try {
  npm run test:e2e -- identite.spec.ts --trace off
  if ($LASTEXITCODE -ne 0) { throw 'Régression sur les parcours ENSA' }
  $env:STAGEENSA_VISUAL_DIR = Join-Path $preuves 'visuel'
  $env:STAGEENSA_CAPTURES_DIR = Join-Path $preuves 'rapport'
  $env:STAGEENSA_CAPTURES = '1'
  $env:STAGEENSA_E2E_WRITE = '1'
  npm run test:e2e -- --trace off
  if ($LASTEXITCODE -ne 0) { throw 'Échec de la recette' }
} finally {
  Remove-Item Env:STAGEENSA_E2E_WRITE,Env:STAGEENSA_CAPTURES -ErrorAction SilentlyContinue
  Pop-Location
}
```

Ajoute les tests manquants pour chaque correction. Conserve les assertions existantes. Interdiction de masquer un défaut avec un délai arbitraire, un test désactivé, un seuil abaissé ou un masquage global du débordement. Si le contrat empêche une amélioration, garde le comportement actuel et indique la donnée nécessaire.

Inspecte 320, 360, 390, 768, 1 024, 1 366 × 768 et 1 440 px. Vérifie au moins une fois le zoom réel à 200 %, le clavier seul et les textes longs. Vise WCAG 2.2 AA. Contrôle les contrastes, les cibles tactiles de 44 px visées sur mobile, l’unicité du titre principal, les libellés et le focus visible. En plus d’axe, compare les positions de l’assistant avec les commandes et les champs après défilement. Un thème clair sous préférence système sombre ne vaut pas validation d’un mode sombre.

Les appels réels à NVIDIA sont hors de ce lot. Vérifie l’ouverture, la fermeture et le clavier de l’assistant sans envoyer de question à un service externe. Ne publie aucun secret, lien d’invitation, cookie, note réelle ou capture contenant des données privées.

## 5. Définition de terminé

Commence l’exécution sans me demander de choisir une nouvelle direction artistique. Pour chaque lot, livre les corrections, la preuve navigateur et les tests associés. Reprends toute régression avant de conclure. Arrête uniquement les ressources temporaires que tu as créées. N’effectue aucun push.

Dans le compte rendu final, donne un verdict **Terminé**, **Partiel** ou **Bloqué**. « Terminé » exige les contrôles applicables exécutés et réussis et une preuve avant/après des parcours modifiés. Un contrôle requis non joué doit rester visible avec son motif. Si une partie est bloquée, poursuis les tâches indépendantes.

Fournis un tableau par écran avec le problème constaté, la correction ou le motif de conservation, les fichiers, la preuve et le statut. Ajoute les commandes réellement lancées, les nombres de tests réussis, échoués ou ignorés, les limites, et au plus trois améliorations restantes classées par impact. Distingue les cas simulés, les tests sur la démo et les vérifications humaines. Ne déclare jamais un écran parfait sur la seule base d’un test automatique.
