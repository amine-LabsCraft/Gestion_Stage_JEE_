# Plan de réalisation · StageENSA

Ordre des dépendances imposé. Estimations en heures de travail, incluant les tests et la documentation, hors arbitrages, sans promesse calendaire. Le passage de lot exige la recette du précédent. Les migrations après V3 sont indicatives et restent strictement additives. Pour chaque ligne fonctionnelle, spécification, test d'autorisation négatif et d'archive, contrat, démonstration, captures et relecture s'ajoutent aux contrôles indiqués. Les noms Java et React ci-dessous désignent les fichiers sources correspondants.

| N° | Point | Fichiers principaux | Migration | Tests imposés ou proposés | Vérification | Risque | h |
|---|---|---|---|---|---|---|---:|
| 0.C0 | Garde-fous | pom.xml, ArchitectureTest, package.json, ci.yml, lefthook.yml | — | 6 règles et témoin négatif, socle complet | ArchUnit, JaCoCo, SpotBugs, Spotless, gitleaks, knip, size-limit | dette préexistante | 12 |
| 0.C1 | Invitation, oubli et changement | accounts, shared/security, shared/notify, DemoSeeder, App, Accounts, Members | V3 comptes, jetons, file | PasswordLifecycleIT 11 cas, PasswordPolicyTest, TokenServiceTest, fragment et parcours Mailpit | MySQL, Mockito, Vitest, Playwright, axe, oasdiff | rejeu, RG6, secret | 32 |
| 0.C2 | Connexion | SessionController, LoginThrottle, SecurityConfig | V4 login_throttle | LoginThrottleIT 8 cas dont 20 appels concurrents et désactivation | MySQL, SchoolTime | déni de service | 12 |
| 0.C3 | Production | application-prod.yml, SecurityConfig, nginx.conf | — | SecurityHeadersProdIT, csp-sans-violation.spec.ts | HTTPS, Playwright | CSP et cookies | 10 |
| 0.C4 | Images et CI complète | Dockerfiles, compose.prod.yaml, ci.yml | — | pile neuve, rechargement SPA, cinq jobs | Compose, actionlint, hadolint, Trivy | publication interdite | 16 |
| 0.C5 | Recherche | OfferQueries, AccountQueries, AgreementQueries, rec02-mesure.sh | V5 FULLTEXT | RechercheOffresIT 15 références, RG6, plans avant/après | EXPLAIN, k6 | rappel et accents | 16 |
| 0.C6 | Pièces | DocumentStore, DocumentService, outil de reprise | V6 emplacement | DocumentStoreContractTest, MigrationFichiersIT, TelechargementHorsPerimetreIT, fichierAltereSurDisqueDetecte | JUnit + SHA-256 | perte de pièces | 24 |
| 0.C7 | Découpage et SSE | App, Layout, ErrorBoundary, notifications | — | frontière, NotificationStreamIT et repli | Vitest, Awaitility, size-limit | fuite intersession | 16 |
| 0.C8 | Courriels | MailDispatcher, templates/mail, Ics | V7 gabarit et paramètres | GabaritsCourrielsIT, IcsTest | Mailpit | échappement | 12 |
| 0.C9 | Tâches | ScheduledJobs, MailQueueHealth | V8 shedlock | ShedLockIT, MetriquesTachesIT | MySQL, Actuator | double traitement | 10 |
| 0.C10 | Mutations | pom.xml, tests services et états | — | GradeCalculator, politique, états, limitation, recherche et rendu | Mockito, PIT ≥70 % | coût | 12 |
| 0.C11 | Rapport | docs/RAPPORT.md | — | trois corrections, comparaison README et TeX | git diff | divergence | 2 |
| 0.C12 | Swagger | application*.yml, docs/api | — | connexion et POST avec CSRF, collection | Swagger, Spectral, Postman | fuite d'exemples | 5 |
| 2.A | Fondations U3 | styles.css, login.css, assistant.css, composants | — | contrastes, thèmes, zoom, états | Storybook a11y, axe | régression | 18 |
| 2.B | U1–U2 | DataTable, Pagination, *Queries, listes | — | tris interdits, filtres retour et pagination bornée | MySQL, Vitest, axe | contrats v1 | 26 |
| 1.1 | Référentiels | rooms, programs, criteria, accounts, coordination | salles et versions | capacité, RG46, rôles | MySQL + e2e | historiques | 28 |
| 1.2 | Import | imports, ImportWizard | batch, row | 5000 lignes, doublons, rollback et invitations | CSV, POI, JUnit | fichiers malformés | 32 |
| 1.3 | Planning et ICS | DefenseService, Calendar, subscriptions | abonnements | concurrence, suggestions, révocation | MySQL, Playwright | conflits | 44 |
| 1.4 | PDF et QR | documents, Verification, Signature | codes et preuves | 5 essais, péremption, PDF minimal | ZXing, JUnit | divulgation | 38 |
| 1.5 | Accueil U7 | teacher/Dashboard, TeacherQueries | — | charge, droits et délais | SQL, axe | périmètre | 14 |
| 1.6 | Entreprises | companies, Directory | évaluations | seuil strictement supérieur à trois | SQL + e2e | anonymat | 20 |
| 1.7 | Favoris | offers, Catalog, SavedSearch | favoris et alertes | dédoublonnage, pertinence | MySQL, Mailpit | spam | 20 |
| 1.8 | Fil par stage | internships, Thread | messages et pièces | tiers, non-modification et archive | MySQL, e2e | RG6 | 24 |
| 1.9 | Préférences | notify, Preferences | abonnements, résumé | fréquence et reprise | Awaitility, Mailpit | doublons | 14 |
| 1.10 | Pilotage | reporting, Charts, Exports | index après mesure | agrégats, Excel, PDF, injection | SQL, POI, k6 | confidentialité | 28 |
| 1.11 | Données personnelles | accounts, Retention, Notice | politique | export propriétaire, simulation à blanc | MySQL, audit | R8 à arbitrer avant anonymisation | 24 |
| 1.12 | Langues, SSO, installation | locales, SecurityConfig, vite.config, compose | liens OIDC | RTL, adresse vérifiée, caches sans API | Keycloak, Playwright | rôles, R17 | 56 |
| 2.C | U4 | formulaires et garde de navigation | — | fermeture, brouillon en mémoire seulement | Vitest, e2e | données personnelles | 12 |
| 2.D | U5–U6 | Layout, CommandPalette, PageIntro, Search | — | clavier, retour et recherche RG6 | axe, SQL | fuite de résultat | 18 |
| 2.E | U8 et parcours | DataTable, formulaires, graphiques | — | fiches, 360/768/1440, clair/sombre, lecteur d'écran | axe, captures, Lighthouse | lisibilité | 30 |
| 3.1 | Supervision | compose.prod, logback, Actuator | — | corrélation sans secret et alertes | Prometheus, ZAP | exposition | 18 |
| 3.2 | Sauvegardes et restauration | scripts, RUNBOOK, ci.yml | retour documenté | restauration isolée, rotation et intégrité | mysqldump, Trivy, k6 | perte ou divulgation | 22 |

## Arbitrages

Trois réponses reçues. Chiffrer la file sensible avec une clé dédiée en environnement. Exiger une filière commune au créateur initial et au coordinateur qui renvoie. Adapter les tests impactés par le retrait du mot de passe et renforcer le parcours Mailpit. Aucune question bloquante restante sur C0–C1.

**F1.5, D09 et D11 restent à l'encadrant.** La ligne 1.5 du plan est le cinquième chantier du lot 1 et ne tranche pas F1.5. Hors périmètre actuel, l'anonymisation d'archives est en tension avec R8 et un brouillon local persistant avec R17. Ne faire aucune écriture en archive ni persistance locale de données personnelles sans arbitrage.
