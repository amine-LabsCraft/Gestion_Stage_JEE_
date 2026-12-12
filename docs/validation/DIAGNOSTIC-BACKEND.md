# StageENSA — Diagnostic du backend du 12 décembre 2026

La revue a porté sur les parcours métier Spring, les DTO, les requêtes MySQL, les deux migrations Flyway, les tâches planifiées et les écrans qui consomment ces données. L’inventaire compte 92 sources Java applicatives, 14 fichiers Java de test et 38 tables dans V1. Les vérifications fonctionnelles ont ciblé les scénarios ci-dessous.

**Suite donnée (recette de finalisation du même jour).** Onze écarts sont corrigés et vérifiés par des tests de régression. D11 reste à arbitrer. Voir le [bilan de recette](RECETTE-2026-12-12.md). Le texte ci-dessous décrit l’état observé avant correction.

**À traiter en premier.** Le cas D12 montre une variation d’effectif après archivage. Les cas D06 et D10 montrent des informations de rendez-vous périmées. Les cas D07 et D08 concernent des incohérences de jury et de calendrier. Les cas D09 et D11 nécessitent une décision explicite sur les règles. Le [prompt détaillé de Claude](../ui/REFONTE-CLAUDE.md) précise les fichiers, les changements à réaliser et les critères de recette.

## Conditions de mesure

- Copie temporaire de `backend/pom.xml` et de `backend/src`, Java 21, Maven 3.9.11 hors ligne, profil `test`, MySQL 8.4 temporaire en READ COMMITTED et horloge de test contrôlée. Identités, pièces et données fictives.
- Les scénarios passent par les services Java et la base MySQL. Le cas D01 simule l’expéditeur avec deux travailleurs synchronisés. Il mesure le nombre d’appels, sans connexion SMTP. Les autres scénarios lisent les données persistées ou les projections de services. Ce diagnostic ne fait pas intervenir le navigateur.
- Les douze méthodes de [PassageDiagnosticIT.java](PassageDiagnosticIT.java) ont pu s’exécuter. Elles contrôlent les préconditions et impriment des observations. Elles sont séparées de la suite standard et ne constituent pas douze validations métier supplémentaires.

## Observations brutes

```text
OBS D01 simulatedCalls=2 reportedSent=2 rowsSent=1
OBS D02 iidDashboard=1 iidQueue=0
OBS D03 dashboard=0 before=ACCEPTEE afterOtherConfirmation=ANNULEE
OBS D04 tutor=15 finalGrade=null mention=null defense=null
OBS D05 agreements=2 firstId=3 secondId=4 dashboardId=4 reportDeadlines=1
OBS D06 booked=A102 notificationsA101=4 notificationsA102=0
OBS D07 activeNewSupervisor=1 newSupervisorInJury=0
OBS D08 agreementEnd=2027-06-30 defense=2027-06-12 status=PLANIFIEE
OBS D09 versions=[{version_no=1, jury_weight=60.00, tutor_weight=40.00, final_grade=16.00}, {version_no=2, jury_weight=50.00, tutor_weight=50.00, final_grade=14.50}]
OBS D10 interview=Salle Verte messagesRed=1 messagesGreen=0
OBS D11 agreement=ANNULEE application=CONFIRMEE replacement=TYPE_ALREADY_CONFIRMED
OBS D12 removal=OK archivedEnrollmentBefore=10 after=9
```

Les identifiants et les effectifs absolus dépendent des données créées dans cette classe. Pour D12, comparer les effectifs avant et après. Pour D09, le jury passe de 20/20 à 19/20 de moyenne, et le tuteur a attribué 10/20. À 60/40, la note corrigée serait 15,40. À 50/50, le service produit 14,50.

## Rejouer le diagnostic de référence

1. Reprendre la version du backend à auditer dans une copie de travail jetable. Copier le [fichier de diagnostic](PassageDiagnosticIT.java) dans `src/test/java/ma/ensa/stageensa/` de cette copie. Le fichier sous `docs/` reste hors de la découverte Maven habituelle.
2. Créer une base de test vide dans un conteneur MySQL 8.4 temporaire sur un port local distinct. Utiliser un compte qui n’a accès qu’à ce schéma. Configurer le processus avec `STAGEENSA_DB_HOST`, `STAGEENSA_TEST_DB_PORT`, `STAGEENSA_TEST_DB_NAME`, `STAGEENSA_TEST_DB_USER` et `STAGEENSA_TEST_DB_PASSWORD`. **Vérifier la cible avant le lancement.** La classe de base `IntegrationTest` exécute `flyway.clean()` sur le schéma de test.
3. Dans la copie, exécuter `mvn -B -ntp -Dtest=PassageDiagnosticIT test` ou le wrapper du projet. Conserver les lignes `OBS D01` à `OBS D12` et le bilan Surefire. Seule la sortie de référence du 12 décembre est reproduite ci-dessus.
4. Après correction, écrire des assertions sur les résultats attendus dans les classes de test du backend. Adapter les appels aux éventuels nouveaux DTO. Une exception métier nouvellement attendue doit être vérifiée explicitement. Garder la trace d’origine intacte et consigner les nouvelles mesures séparément. Arrêter le conteneur temporaire de la recette.
