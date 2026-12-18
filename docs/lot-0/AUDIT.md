# StageENSA · Audit préalable du lot 0

Base de lecture 768b8e3, comparaison avec origin/main 6ef3ea9 (seul le badge README change). Repères avant travaux. J = backend/src/main/java/ma/ensa/stageensa, T = son équivalent de test, F = frontend/src, M = backend/src/main/resources/db/migration. Une absence est établie par recherche dans le périmètre entier et illustrée par le point d'intégration. Les observations de code ne valent pas mesures d'exécution.

## 1. Constats de l'architecte

| Point | Verdict | Preuve et limite | Impact |
|---|---|---|---|
| C0 | Nuancé | backend/pom.xml:97–114 Surefire seul avec Boot, frontend/package.json:9–15 ESLint et TypeScript existent. Pas de garde d'architecture, de couverture ni de workflow versionné. | Bloquant |
| C1 | Confirmé | J/accounts/AccountService.java:130,263, F/features/coordination/Accounts.tsx:122 et company/Members.tsx:42. Secret imposé par un tiers, aucune route pour le remplacer. | Bloquant |
| C2 | Confirmé | J/accounts/SessionController.java:57–60 et J/shared/security/SecurityConfig.java:50–65. Le fournisseur vérifie l'état avant le secret, exception distincte, aucun compteur. | Important |
| C3 | Nuancé | backend/src/main/resources/application.yml:57 et J/shared/security/SecurityConfig.java:67–87. Absence de profil prod et politiques explicites, HSTS par défaut de Spring uniquement en HTTPS. | Bloquant en production |
| C4 | Confirmé | compose.yaml:1, backend/pom.xml:97. Aucun Dockerfile applicatif ni .github/workflows dans git ls-files. | Important |
| C5 | Nuancé | J/offers/OfferQueries.java:99, accounts/AccountQueries.java:119, agreements/AgreementQueries.java:129. LIKE avec préfixe joker, d'autres filtres peuvent réduire les lignes. EXPLAIN nécessaire. | Important |
| C6 | Nuancé | M/V1__schema.sql:55 contenu binaire, J/internships/InternshipService.java:127 règle dédiée au rapport final déjà présente. | Important |
| C7 | Nuancé | F/App.tsx:1–32,96 imports directs, F/components/Layout.tsx:65 délai 60 s. F/features/defenses/Unavailabilities.tsx:21 existe. Aucune frontière globale. Taille à mesurer. | Important |
| C8 | Confirmé | J/shared/notify/MailDispatcher.java:83–87 SimpleMailMessage. | Confort |
| C9 | Nuancé | J/reporting/ScheduledJobs.java:42,53,64,75 avertissements sans verrou de tâche. La file dispose déjà d'une réservation. | Important |
| C10 | Confirmé | backend/pom.xml:85 starter test, aucun import org.mockito dans T. T/ConcurrencyIT.java:215 illustre les tests réels à conserver. | Important |
| C11 | Confirmé | docs/RAPPORT.md:3,19,228 et README.md:563–567 équipe, assistant, décompte. Comparer aussi la version TeX au point C11. | Confort |
| C12 | Nuancé | application.yml:74 et J/shared/security/SecurityConfig.java:71,83. Protection active sans option CSRF Swagger. Échec en navigateur à reproduire en C12. | Important |
| U1 | Confirmé | DESIGN.md:15, F/features/coordination/Accounts.tsx:54, J/accounts/AccountQueries.java:119. Ordre SQL fixe, pas de commande de tri ni aria-sort. | Important |
| U2 | Nuancé | F/features/coordination/Accounts.tsx:75, Audit.tsx:55, Validations.tsx:79. Le catalogue comporte aussi une pagination (Catalog.tsx:186). | Confort |
| U3 | Confirmé | F/styles.css:92,245,299,379,413,417,431,448,458. Huit seuils distincts incluant les conteneurs. Occurrences hex hors racine 38 + 4 login.css + 4 assistant.css. | Confort |
| U4 | Confirmé | F/features/student/Profile.tsx:1 et F/App.tsx:1–32. Ni useBlocker ni beforeunload. | Important |
| U5 | Confirmé | F/components/Layout.tsx:120 navigation sans recherche globale. | Confort |
| U6 | Confirmé | F/components/ui.tsx:26 retour simple. | Confort |
| U7 | Confirmé | F/App.tsx:96 redirection vers une liste. | Important |
| U8 | Infirmé | DESIGN.md:16, F/styles.css:449–456 et F/features/coordination/Accounts.tsx:53,59. Fiches par conteneur à 44 rem avec data-label. Contrôler à 768 px et au lecteur d'écran. | Confort |

## 2. Autres écarts ou risques

| Impact | Preuve | Conséquence et contrôle proposé |
|---|---|---|
| Bloquant sur base partagée | T/support/IntegrationTest.java:77 | clean() efface le schéma de la suite. Exécuter sur MySQL jetable, refuser une base confondue avec la démo avant nettoyage. |
| Important | J/shared/error/GlobalExceptionHandler.java:79,102 et J/reporting/ScheduledJobs.java:75 | Un message SQL brut ou une exception peut contenir une valeur. Simuler un doublon synthétique et inspecter les journaux expurgés. |
| Important | J/agreements/AgreementQueries.java:179–185 | Une lecture de commentaires par rapport. Compter les requêtes avec 1 puis 20 rapports et grouper par id. |
| Important | J/demo/DemoClock.java:30 | Heure système hors shared.time. Geler la dette existante dans C0, basculer ultérieurement sur une horloge injectée. |
| Important | T/ConcurrencyIT.java:215, T/ArchivedAccountIT.java:73 | Attentes fixes sensibles à la charge. Remplacer après autorisation par synchronisation et Awaitility sans alléger les assertions. |
| Confort | F/features/common/Notifications.tsx:16 | Limite à 100, tester l'accès à la 101e notification et prévoir une navigation. |
| Important | M/V1__schema.sql:88–99 | Aucune association filière-enseignant. Pour un renvoi, croiser les filières actuelles du créateur initial et de l'appelant. Tester le renvoi en chaîne. |
| Important | T/support/IntegrationTest.java:140,148 et frontend/e2e/ecritures.spec.ts:105 | Les fixtures et le scénario initial dépendent de la rupture C1. Adaptation renforcée autorisée, garder les assertions existantes. |

## 3. Décisions et compatibilité

Socle conservé, Spring Boot 3.5.16 avec Java 21 et MySQL 8.4, React et React DOM 19.3.1, Vite 8.4.2, TypeScript 6.0.3, Node 22.18.0 local. Les versions futures sont des cibles de verrouillage vérifiées sur métadonnées, leur intégration sera éprouvée au lot correspondant. Les outils CLI s'exécutent séparément. Aucune dépendance future ajoutée au runtime C0.

| Décision | Avis | Version, compatibilité ou condition |
|---|---|---|
| Session | Applicable | Spring Security et MVC du BOM Boot 3.5.16, Servlet Jakarta, cookie et CSRF. |
| Mots de passe | Applicable | BCrypt de Spring Security coût 12, nbvcxz 1.5.1 Java, pas de couplage Spring. Vérifier le score et le nombre d'octets. |
| Jetons | Applicable | SecureRandom, SHA-256 et MessageDigest.isEqual JDK 21, verrou et UPDATE MySQL 8.4. Fragment éphémère imposé par C1. |
| Limitation | Applicable | JDBC Boot 3.5.16, MySQL 8.4, SchoolTime. |
| Courriels | Applicable avec arbitrage reçu | starter Thymeleaf 3.5.16 en C8. Corps sensible chiffré AES-GCM Java 21 avant mise en file dès C1. |
| Temps réel | Applicable | SseEmitter du starter web 3.5.16. Signal minimal, 25 s et repli 60 s. |
| Planification | Applicable | shedlock-spring et provider-jdbc-template 6.11.0, série 6 testée avec Spring 6.2, Java ≥ 17. |
| Fichiers | Applicable | NIO et SHA-256 JDK 21, double lecture pour la transition. |
| Recherche | Objection de numérotation | MySQL 8.4 FULLTEXT. La mention V3 de C5 contredit l'ordre détaillé. V3 est nécessaire à C1, C5 prendra le prochain numéro libre. |
| Listes | Objection de contrat | Tri via enum et page 0, taille 1–100. Convertir une réponse tableau en objet violerait R12. Prévoir une représentation paginée opt-in. |
| Import | Applicable | Commons CSV 1.14.1 et POI OOXML 5.5.1 Java, contrôler le graphe Commons IO et les limites d'expansion ZIP à l'intégration. |
| Excel | Applicable | POI 5.5.1 SXSSF, textes neutralisés, suppression des fichiers temporaires. |
| QR | Applicable | ZXing core 3.5.4 Java, 128 bits en base32. |
| Signature | Applicable | SecureRandom JDK 21, empreinte protégée, option éteinte, 5 essais et 10 min. |
| Données front | Applicable | hooks React 19.3.1 et client existant. |
| Tableaux | Applicable | composants natifs React 19, aucune dépendance. |
| Graphiques | Applicable | SVG, modules ESM d3-scale 4.0.3 et d3-shape 3.2.1 optionnels, sans pair React. |
| Calendrier | Applicable | react-big-calendar 1.20.0 accepte React/DOM 19, date-fns 4.4.0. Tester le localiseur et le clavier avec Vite 8. |
| Palette | Applicable | cmdk 1.1.1 déclare React et DOM 19. |
| i18n | Applicable | i18next 27.2.15 et react-i18next 18.0.3, React ≥18, TS 6 accepté. |
| PWA | Applicable | vite-plugin-pwa 2.0.0 accepte Vite 8, Workbox 7.4.1, exclure API et documents. |
| Tests front | Applicable | MSW 3.0.11, Vite ≥6, TS ≥5.9, Node ≥22.12. Vitest et coverage-v8 5.1.2 alignés. |
| SSO | Applicable | starter oauth2-client 3.5.16, Keycloak 26.8.3 séparé par OIDC. |
| Livraison | Applicable | Nginx frontal et Temurin JRE 21, images à fixer par digest au C4, aucune publication. |
| Observabilité | Applicable | Micrometer géré par Boot 3.5.16, logstash-logback-encoder 8.1 pour Jackson 2, éviter le passage à Jackson 3. |
| Qualité | Applicable | ArchUnit 1.5.1, JaCoCo 0.8.16, SpotBugs Maven 4.10.5.0, FindSecBugs 1.14.0, Spotless 3.12.0. Vérification réelle dans C0. |

### Outillage hors application

Prettier 3.10.3, knip 6.56.2, size-limit et @size-limit/file 12.0.0 (la série 14 exige Node 22.19+), lefthook 2.3.3, commitlint CLI et configuration conventionnelle 21.3.0, gitleaks 8.30.1, Spectral CLI 6.17.1, oasdiff 1.46.0, actionlint 1.7.12, Dependency-Check 13.1.0, Semgrep 1.190.0 et Trivy 0.77.0. JUnit, Mockito, AssertJ et Awaitility sont fournis par le starter Boot de test. Playwright 1.65.2, axe Playwright 4.10.2 et Testing Library 16.3.3 sont déjà épinglés. Tests de lot et déploiement à isoler du build local avec PIT 1.31.0 + JUnit5 plugin 1.2.3, Schemathesis 4.36.3, k6 2.4.0, ZAP 2.17.1, hadolint 2.17.0, Lighthouse CI 0.18.0 sur Node 24, Mailpit 1.35.1, openapi-to-postmanv2 6.4.6. Storybook et addon-a11y 11.0.7 au lot 2. Testcontainers facultatif écarté en faveur de conteneurs dédiés, Dependabot hebdomadaire.

Contrôles documentaires et registres consultés pour distinguer compatibilité déclarée et exécution locale. Voir [Spring Boot](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [ShedLock](https://github.com/lukas-krecan/ShedLock#compatibility-matrix), [Maven Central](https://repo.maven.apache.org/maven2/), [calendrier](https://registry.npmjs.org/react-big-calendar/1.20.0), [cmdk](https://registry.npmjs.org/cmdk/1.1.1), [i18n](https://registry.npmjs.org/react-i18next/18.0.3), [PWA](https://registry.npmjs.org/vite-plugin-pwa/2.0.0), [MSW](https://registry.npmjs.org/msw/3.0.11), [ArchUnit](https://www.archunit.org/userguide/html/000_Index.html), [JaCoCo](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html), [OWASP récupération](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html) et [stockage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html).
