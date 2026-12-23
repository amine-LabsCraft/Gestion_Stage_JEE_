package ma.ensa.stageensa.demo;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.accounts.AccountService;
import ma.ensa.stageensa.accounts.ProfileService;
import ma.ensa.stageensa.agreements.AgreementService;
import ma.ensa.stageensa.applications.ApplicationService;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.internships.SupervisionService;
import ma.ensa.stageensa.offers.OfferDtos;
import ma.ensa.stageensa.offers.OfferService;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.reporting.YearAdminService;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.config.AppProperties;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SeedLock;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Jeu de démonstration fictif et relançable (P10). Il recrée la base de démonstration (nom terminé par « _demo »
 * obligatoire) puis rejoue l'historique au travers des services métier, avec une horloge simulée qui ne dépasse
 * jamais l'heure réelle. Les dates sont relatives au jour du seed : la démonstration se fait ensuite à l'heure
 * système. Toutes les personnes, entreprises et adresses (domaine réservé .example) sont fictives.
 */
@Component
@Profile("demo")
@ConditionalOnProperty(prefix = "stageensa.demo", name = "seed", havingValue = "true")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final JdbcTemplate jdbc;
    private final Flyway flyway;
    private final DemoClock clock;
    private final ZoneId zone;
    private final PasswordEncoder encoder;
    private final DemoDocuments docs;
    private final AppProperties properties;
    private final AccountService accounts;
    private final ProfileService profiles;
    private final OfferService offers;
    private final ApplicationService applications;
    private final AgreementService agreements;
    private final SupervisionService supervisions;
    private final InternshipService internships;
    private final DefenseService defenses;
    private final YearAdminService yearAdmin;

    private String password;
    private LocalDate anchor;
    private Actor coordInfo;
    private Actor coordGenie;
    private final Map<String, Actor> teachers = new LinkedHashMap<>();
    private final Map<String, Co> companies = new LinkedHashMap<>();
    private final Map<String, Actor> students = new LinkedHashMap<>();
    private final Map<Long, Integer> supervisionLoad = new HashMap<>();
    private int studentSeq = 0;

    record Co(String key, long companyId, Actor manager, Actor tutor, String city) {
    }

    public DemoSeeder(JdbcTemplate jdbc, Flyway flyway, DemoClock clock, ZoneId schoolZone, PasswordEncoder encoder,
                      DemoDocuments docs, AppProperties properties, AccountService accounts,
                      ProfileService profiles, OfferService offers,
                      ApplicationService applications, AgreementService agreements, SupervisionService supervisions,
                      InternshipService internships, DefenseService defenses, YearAdminService yearAdmin) {
        this.jdbc = jdbc;
        this.flyway = flyway;
        this.clock = clock;
        this.zone = schoolZone;
        this.encoder = encoder;
        this.docs = docs;
        this.properties = properties;
        this.accounts = accounts;
        this.profiles = profiles;
        this.offers = offers;
        this.applications = applications;
        this.agreements = agreements;
        this.supervisions = supervisions;
        this.internships = internships;
        this.defenses = defenses;
        this.yearAdmin = yearAdmin;
    }

    @Override
    public void run(ApplicationArguments args) {
        String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
        if (database == null || !database.endsWith("_demo")) {
            throw new IllegalStateException("Seed de démonstration refusé : la base « " + database
                    + " » ne se termine pas par _demo.");
        }
        password = properties.demo() == null ? null : properties.demo().password();
        if (password == null || password.length() < 8) {
            throw new IllegalStateException("Renseigner STAGEENSA_DEMO_PASSWORD (8 caractères au moins) dans l'environnement.");
        }
        long started = System.currentTimeMillis();
        SeedLock.set(true);
        try {
            anchor = LocalDate.now(zone);
            Flyway.configure().configuration(flyway.getConfiguration()).cleanDisabled(false).load().clean();
            flyway.migrate();
            seed();
        } finally {
            clock.reset();
            SeedLock.set(false);
        }
        log.info("Démo : base {} recréée en {} ms ({} comptes, {} offres, {} candidatures, {} conventions).", database,
                System.currentTimeMillis() - started, count("SELECT COUNT(*) FROM account"),
                count("SELECT COUNT(*) FROM offer"), count("SELECT COUNT(*) FROM application"),
                count("SELECT COUNT(*) FROM agreement"));
    }

    // ------------------------------------------------------------------ scénario

    private void seed() {
        long currentYear = jdbc.queryForObject("SELECT id FROM academic_year WHERE is_current = 1", Long.class);
        abs(LocalDate.of(2025, 9, 1), 9, 0);
        coordInfo = coordinator("coord.info@stageensa.example", "Pr. Nadia Berrada", "IID", "GI");
        coordGenie = coordinator("coord.genie@stageensa.example", "Pr. Karim Tazi", "GE", "GPEE", "RST");
        long archivedYear = openPreviousYear(currentYear);

        abs(LocalDate.of(2025, 9, 15), 10, 0);
        teachersAndCompanies();
        archivedCohort();

        setCurrent(currentYear, archivedYear);
        abs(LocalDate.of(2026, 9, 2), 9, 0);
        yearAdmin.archive(coordInfo, archivedYear);

        at(-200, 9, 0);
        currentStudents();
        pendingAndRefusedCompanies();
        finishedPfeCohort();
        runningPfeCohort();
        currentCohort();
        summerOffers();
        quietHistory();
    }

    /**
     * Les courriels de l'historique simulé ne sont pas envoyés (seuls ceux de la démonstration arrivent dans
     * Mailpit) ; les notifications de plus de trois jours sont marquées lues, les plus récentes restent à lire.
     */
    private void quietHistory() {
        jdbc.update("DELETE FROM mail_outbox");
        jdbc.update("UPDATE notification SET read_at = created_at WHERE created_at < ?",
                Sql.utc(atDate(anchor.minusDays(3), 0, 0)));
    }

    private void teachersAndCompanies() {
        teacher("amrani", "Pr. Fatima Amrani", "Informatique");
        teacher("rami", "Pr. Omar Rami", "Informatique");
        teacher("idrissi", "Pr. Khadija Idrissi", "Mathématiques appliquées");
        teacher("bennani", "Pr. Mehdi Bennani", "Informatique");
        teacher("chraibi", "Pr. Leila Chraibi", "Génie électrique");
        teacher("elfassi", "Pr. Rachid El Fassi", "Informatique");
        teacher("lahlou", "Pr. Sanae Lahlou", "Réseaux et télécommunications");
        teacher("ouazzani", "Pr. Adil Ouazzani", "Génie des procédés");

        company("atlas", "Atlas Systèmes", "Informatique", "Khouribga", "Mounia Alaoui", "Responsable RH", "Driss Benkirane");
        company("cedre", "Cèdre Conseil", "Conseil", "Casablanca", "Hind Lahrichi", "Directrice associée", "Samir Ennaji");
        company("observatoire", "Observatoire des mobilités", "Transport", "Rabat", "Nabil Chami", "Directeur", "Asmae Zerouali");
        company("phosphore", "Phosphore Analytics", "Industrie minière", "Khouribga", "Latifa Hamdouchi", "Responsable recrutement", "Younes Gharbi");
        company("oasis", "Oasis Énergie", "Énergie", "Marrakech", "Rachida Ammor", "Responsable RH", "Tarik Belmahi");
        company("medina", "Medina Logistique", "Logistique", "Fès", "Abdelali Senhaji", "Directeur des opérations", "Sofia Kabbaj");
        company("argane", "Argane Digital", "Informatique", "Agadir", "Imad Oubaha", "Gérant", "Najat Aït Baha");
        company("kasbah", "Kasbah Réseaux", "Télécommunications", "Tanger", "Jamal Bakkali", "Responsable technique", "Rim Temsamani");
        company("saphir", "Saphir Industrie", "Industrie", "Kénitra", "Khalid Raji", "Responsable RH", "Btissam Jaidi");
        company("ifrane", "Ifrane Data Lab", "Informatique", "Rabat", "Loubna Cherkaoui", "Directrice data", "Othmane Slaoui");
    }

    /** Année 2025-2026 : promotion diplômée, soutenances et PV validés, puis archivage (RG48). */
    private void archivedCohort() {
        abs(LocalDate.of(2025, 9, 20), 10, 0);
        Actor walid = student("Walid Hajji", "IID", 5);
        Actor siham = student("Siham Rachidi", "IID", 5);
        Actor amine = student("Amine Lazrak", "IID", 5);
        Actor soukaina = student("Soukaina Barrada", "GI", 5);
        Actor mounir = student("Mounir Belkadi", "GI", 5);
        Actor fz = student("Fatima-Zahra Kadiri", "GI", 5);

        abs(LocalDate.of(2025, 10, 1), 10, 0);
        LocalDate start = LocalDate.of(2026, 2, 2);
        LocalDate deadline = LocalDate.of(2025, 12, 15);
        long o1 = offer(co("atlas"), "Supervision d'une chaîne de traitement de données", OfferType.PFE, 4, start, deadline, 2,
                List.of("Java", "Spark"), "IID", "GI");
        long o2 = offer(co("phosphore"), "Détection d'anomalies sur capteurs miniers", OfferType.PFE, 4, start, deadline, 2,
                List.of("Python", "Séries temporelles"), "IID");
        long o3 = offer(co("ifrane"), "Catalogue de données et gouvernance", OfferType.PFE, 4, start, deadline, 2,
                List.of("SQL", "Gouvernance"), "IID", "GI");

        abs(LocalDate.of(2025, 11, 5), 11, 0);
        Map<Actor, Long> chosen = new LinkedHashMap<>();
        chosen.put(walid, o1);
        chosen.put(soukaina, o1);
        chosen.put(siham, o2);
        chosen.put(amine, o2);
        chosen.put(mounir, o3);
        chosen.put(fz, o3);
        Map<Actor, Long> extra = Map.of(walid, o2, siham, o3, mounir, o1);
        Map<Actor, Long> apps = new LinkedHashMap<>();
        chosen.forEach((s, o) -> apps.put(s, apply(s, o)));
        List<Long> extraApps = new ArrayList<>();
        extra.forEach((s, o) -> extraApps.add(apply(s, o)));

        abs(LocalDate.of(2025, 11, 20), 9, 0);
        for (long app : extraApps) {
            reject(app, "Profil retenu pour une autre offre de l'entreprise.");
        }
        apps.forEach((s, app) -> accept(app, 2));
        abs(LocalDate.of(2025, 11, 24), 18, 0);
        Map<Actor, Long> agreementsBy = new LinkedHashMap<>();
        apps.forEach((s, app) -> agreementsBy.put(s, applications.confirm(s, app).agreementId()));

        String[] sups = {"amrani", "bennani", "rami", "idrissi", "elfassi", "amrani"};
        String[][] juries = {{"rami", "idrissi"}, {"amrani", "rami"}, {"idrissi", "bennani"}, {"amrani", "bennani"},
                {"rami", "amrani"}, {"elfassi", "rami"}};
        int[][] grades = {{15, 16, 14}, {12, 13, 12}, {17, 16, 18}, {11, 12, 13}, {14, 15, 15}, {16, 17, 16}};
        int[][] tutor = {{15, 15, 16, 14, 15}, {12, 13, 12, 14, 13}, {17, 18, 17, 16, 17}, {12, 11, 13, 12, 12},
                {15, 14, 15, 16, 15}, {16, 16, 17, 15, 16}};
        int i = 0;
        for (var e : agreementsBy.entrySet()) {
            Actor s = e.getKey();
            long g = e.getValue();
            Co c = companyOfAgreement(g);
            abs(LocalDate.of(2025, 12, 2), 10, i);
            completeAndValidate(c, g, "Projet de fin d'études " + (i + 1) + " : " + subjectOf(g), true, new BigDecimal("3000.00"));
            assign(g, teachers.get(sups[i]));
            abs(LocalDate.of(2025, 12, 12), 15, i);
            agreements.sign(c.manager(), g, docs.signed(s, g));

            abs(LocalDate.of(2026, 3, 2), 10, i);
            long r = internships.uploadReport(s, g, "Rapport d'avancement – mars", docs.progress(s, g, 1));
            abs(LocalDate.of(2026, 3, 5), 16, i);
            internships.comment(teachers.get(sups[i]), g, r, "Bon avancement ; détailler la méthode d'évaluation.");
            internships.comment(c.tutor(), g, r, "Conforme aux attentes de l'équipe.");

            abs(LocalDate.of(2026, 6, 3), 10, i);
            internships.uploadFinalReport(s, g, "Rapport final", docs.finalReport(s, g));
            abs(LocalDate.of(2026, 6, 4), 11, i);
            evaluate(c.tutor(), g, tutor[i], "Évaluation de fin de stage (données fictives).");

            abs(LocalDate.of(2026, 6, 6), 9, i);
            Actor sup = teachers.get(sups[i]);
            Actor president = teachers.get(juries[i][0]);
            Actor member = teachers.get(juries[i][1]);
            long d = defenses.constituteJury(coordInfo, g, List.of(sup.id(), president.id(), member.id()), president.id());
            defenses.schedule(coordInfo, d, room("B201"), atDate(LocalDate.of(2026, 6, 16), 9 + i, 0));
            clock.set(atDate(LocalDate.of(2026, 6, 16), 9 + i, 50));
            defenses.enterGrade(sup, d, BigDecimal.valueOf(grades[i][0]));
            defenses.enterGrade(president, d, BigDecimal.valueOf(grades[i][1]));
            defenses.enterGrade(member, d, BigDecimal.valueOf(grades[i][2]));
            abs(LocalDate.of(2026, 6, 16), 17, i);
            defenses.validateMinutes(coordInfo, d);
            i++;
        }
    }

    private void currentStudents() {
        String[][] list = {
                {"Amine Ait Ali", "IID", "5"}, {"Youssef Benali", "IID", "5"}, {"Inès Rahmouni", "IID", "5"},
                {"Lina Karim", "IID", "5"}, {"Hicham Mansouri", "IID", "5"}, {"Aya Bennis", "IID", "5"},
                {"Omar Tahiri", "IID", "5"}, {"Nour Zahraoui", "IID", "5"}, {"Anas Kettani", "IID", "5"},
                {"Imane Sqalli", "IID", "5"}, {"Mehdi Alaoui", "IID", "5"}, {"Sara Berrada", "IID", "5"},
                {"Ayoub Chakir", "GI", "5"}, {"Rania Lamrani", "GI", "5"}, {"Zakaria Moussaoui", "GI", "5"},
                {"Houda Naciri", "GI", "5"}, {"Bilal Ziani", "GI", "5"}, {"Kenza Tazi", "GI", "5"},
                {"Reda Haddad", "GI", "5"}, {"Yasmine Ouali", "GI", "5"},
                {"Hamza Sebti", "GE", "5"}, {"Meryem Jabri", "GE", "5"}, {"Ilyas Bouzid", "GE", "5"},
                {"Chaimae Ait Lahcen", "GE", "5"},
                {"Adam Kabbaj", "RST", "4"}, {"Salma Benjelloun", "RST", "4"}, {"Taha Rifai", "RST", "4"},
                {"Hajar Mernissi", "IID", "4"}, {"Yassine Belhaj", "IID", "4"}, {"Oumaima Saidi", "IID", "4"},
                {"Achraf Daoudi", "IID", "4"}, {"Ghita Skalli", "IID", "4"},
                {"Ismail Chafik", "GI", "3"}, {"Nada Filali", "GI", "3"}, {"Karim Essaidi", "GI", "3"},
                {"Lamia Tounsi", "GI", "3"}};
        for (String[] s : list) {
            students.put(s[0], student(s[0], s[1], Integer.parseInt(s[2])));
        }
        Actor amine = st("Amine Ait Ali");
        // Coordonnées fictives : numéros en 0600000, préfixe de CIN « ZZ » et codes Apogée en 99.
        profiles.update(amine, new AccountDtos.ProfileUpdate(null, "+212 600 00 00 01", "amine@universite.stageensa.example",
                "ZZ000001", "99000001", "Python, SQL, statistique, visualisation",
                "https://portfolio.stageensa.example/amine"));
        profiles.update(coordInfo, new AccountDtos.ProfileUpdate(null, "+212 600 00 00 02",
                "nadia.berrada@universite.stageensa.example", null, null, null, null));
        accounts.uploadCv(amine, docs.cv("file", amine));
        profiles.update(st("Youssef Benali"), new AccountDtos.ProfileUpdate(null, null, null, null, "99000002",
                "Java, Spring Boot, MySQL", null));
    }

    private void pendingAndRefusedCompanies() {
        at(-8, 10, 0);
        long nova = accounts.registerCompany(new AccountDtos.CompanyRegistration("Nova Mobilités", "Transport",
                "Casablanca", "Ilham Benslimane", "Fondatrice", "contact@nova.stageensa.example", password));
        long sahara = accounts.registerCompany(new AccountDtos.CompanyRegistration("Sahara Conseil Express", "Conseil",
                "Laâyoune", "Hassan Ouled", "Gérant", "contact@sahara.stageensa.example", password));
        at(-7, 9, 0);
        accounts.decideCompany(coordInfo, companyOf(sahara), false,
                "Informations d'identification de l'entreprise incomplètes (registre de commerce).");
        Actor novaManager = new Actor(nova, Role.ENTREPRISE, "Ilham Benslimane", "contact@nova.stageensa.example");
        at(-6, 15, 0);
        offers.create(novaManager, new OfferDtos.OfferInput("Modélisation de la demande de covoiturage",
                "Construire un modèle de prévision de la demande de covoiturage domicile-travail à partir de données fictives.",
                null, OfferType.PFE, 5, anchor.plusDays(70), anchor.plusDays(30), "Casablanca", "Centre-ville",
                1, List.of(program("IID")), List.of("Python", "Prévision")));
    }

    /**
     * PFE « décalés » terminés avant la démonstration : PV validé (Lina), soutenance tenue hier sans note
     * (Hicham, saisie 14/16/18 en direct), jury constitué à planifier (Aya), soutenance programmée (Omar).
     */
    private void finishedPfeCohort() {
        LocalDate start = anchor.minusMonths(4).minusDays(12);
        LocalDate end = start.plusMonths(4);
        long t1;
        long t2;
        long t3;
        atDate(start.minusDays(45), 10);
        t1 = offer(co("observatoire"), "Analyse des flux de transport urbains", OfferType.PFE, 4, start, start.minusDays(20), 2,
                List.of("SQL", "Python", "Cartographie"), "IID");
        t2 = offer(co("medina"), "Optimisation de la logistique régionale", OfferType.PFE, 4, start, start.minusDays(20), 1,
                List.of("Recherche opérationnelle", "Python"), "IID", "GI");
        t3 = offer(co("phosphore"), "Fiabilisation des données de production", OfferType.PFE, 4, start, start.minusDays(20), 1,
                List.of("Qualité des données", "SQL"), "IID");

        atDate(start.minusDays(35), 11);
        Actor lina = st("Lina Karim");
        Actor hicham = st("Hicham Mansouri");
        Actor aya = st("Aya Bennis");
        Actor omar = st("Omar Tahiri");
        long aLina = apply(lina, t1);
        apply(lina, t3);
        long aHicham = apply(hicham, t2);
        apply(hicham, t1);
        long aAya = apply(aya, t3);
        apply(aya, t2);
        long aOmar = apply(omar, t1);
        atDate(start.minusDays(30), 9);
        accept(aLina, 3);
        accept(aOmar, 3);
        accept(aHicham, 3);
        accept(aAya, 3);
        atDate(start.minusDays(28), 19);
        long gLina = applications.confirm(lina, aLina).agreementId();
        long gHicham = applications.confirm(hicham, aHicham).agreementId();
        long gAya = applications.confirm(aya, aAya).agreementId();
        long gOmar = applications.confirm(omar, aOmar).agreementId();
        rejectPending(t1, t2, t3);

        Object[][] plan = {{gLina, lina, "amrani"}, {gHicham, hicham, "amrani"}, {gAya, aya, "rami"}, {gOmar, omar, "idrissi"}};
        int k = 0;
        for (Object[] p : plan) {
            long g = (Long) p[0];
            Co c = companyOfAgreement(g);
            atDate(start.minusDays(24), 10 + k);
            completeAndValidate(c, g, subjectOf(g), true, new BigDecimal("3500.00"));
            assign(g, teachers.get((String) p[2]));
            atDate(start.minusDays(18), 14 + k);
            agreements.sign(c.manager(), g, docs.signed((Actor) p[1], g));
            progressReports((Actor) p[1], g, c, teachers.get((String) p[2]), start, end, k);
            atDate(end.plusDays(1), 10 + k);
            internships.uploadFinalReport((Actor) p[1], g, "Rapport final", docs.finalReport((Actor) p[1], g));
            k++;
        }
        atDate(end.plusDays(2), 11);
        evaluate(companyOfAgreement(gLina).tutor(), gLina, new int[]{14, 15, 16, 13, 15}, "Stagiaire rigoureuse et autonome.");
        evaluate(companyOfAgreement(gHicham).tutor(), gHicham, new int[]{15, 15, 15, 15, 15}, "Travail solide, bonne intégration.");
        evaluate(companyOfAgreement(gAya).tutor(), gAya, new int[]{16, 15, 17, 14, 16}, "Excellente maîtrise technique.");
        evaluate(companyOfAgreement(gOmar).tutor(), gOmar, new int[]{13, 14, 12, 15, 14}, "Bonne progression sur la période.");

        // Lina : soutenance tenue, notes saisies, PV validé et une demande de rectification en attente (RG43).
        at(-9, 9, 0);
        Actor amrani = teachers.get("amrani");
        long dLina = defenses.constituteJury(coordInfo, gLina, ids("amrani", "rami", "idrissi"), teachers.get("rami").id());
        defenses.schedule(coordInfo, dLina, room("A101"), atDate(anchor.minusDays(6), 10, 0));
        clock.set(atDate(anchor.minusDays(6), 11, 0));
        defenses.enterGrade(amrani, dLina, new BigDecimal("13"));
        defenses.enterGrade(teachers.get("rami"), dLina, new BigDecimal("15"));
        defenses.enterGrade(teachers.get("idrissi"), dLina, new BigDecimal("14"));
        clock.set(atDate(anchor.minusDays(6), 14, 0));
        defenses.validateMinutes(coordInfo, dLina);
        at(-5, 10, 0);
        defenses.requestGradeAmendment(teachers.get("idrissi"), dLina, new BigDecimal("15"),
                "Erreur de report : la note attribuée en séance est 15.");

        // Hicham : jury Amrani (encadrante), Bennani (président), Chraibi ; soutenance d'hier, notes à saisir en démo.
        at(-8, 9, 0);
        long dHicham = defenses.constituteJury(coordInfo, gHicham, ids("amrani", "bennani", "chraibi"),
                teachers.get("bennani").id());
        defenses.schedule(coordInfo, dHicham, room("A102"), atDate(anchor.minusDays(1), 10, 0));

        // Aya : jury constitué (Rami, El Fassi, Lahlou), à planifier pendant la démonstration.
        defenses.constituteJury(coordInfo, gAya, ids("rami", "elfassi", "lahlou"), teachers.get("elfassi").id());

        // Omar : soutenance programmée dans trois jours en A101 avec El Fassi : source du conflit démontré.
        at(-7, 9, 0);
        long dOmar = defenses.constituteJury(coordInfo, gOmar, ids("idrissi", "ouazzani", "elfassi"),
                teachers.get("ouazzani").id());
        defenses.schedule(coordInfo, dOmar, room("A101"), atDate(anchor.plusDays(3), 10, 0));
        at(-4, 18, 0);
        defenses.declareUnavailability(teachers.get("lahlou"), atDate(anchor.plusDays(3), 14, 0),
                atDate(anchor.plusDays(3), 17, 0), "Conseil de département");
    }

    /** PFE en cours (six mois, démarrés il y a 40 jours) : rapports et commentaires, dont un rapport à commenter. */
    private void runningPfeCohort() {
        LocalDate start = anchor.minusDays(40);
        atDate(start.minusDays(40), 10);
        long t4 = offer(co("oasis"), "Supervision énergétique en temps réel", OfferType.PFE, 6, start, start.minusDays(15), 2,
                List.of("IoT", "Python", "Tableaux de bord"), "IID");
        atDate(start.minusDays(30), 11);
        Actor nour = st("Nour Zahraoui");
        Actor anas = st("Anas Kettani");
        long aNour = apply(nour, t4);
        long aAnas = apply(anas, t4);
        atDate(start.minusDays(25), 9);
        accept(aNour, 2);
        accept(aAnas, 2);
        atDate(start.minusDays(23), 18);
        long gNour = applications.confirm(nour, aNour).agreementId();
        long gAnas = applications.confirm(anas, aAnas).agreementId();
        Co c = co("oasis");
        atDate(start.minusDays(20), 10);
        completeAndValidate(c, gNour, subjectOf(gNour) + " – collecte", true, new BigDecimal("3000.00"));
        completeAndValidate(c, gAnas, subjectOf(gAnas) + " – visualisation", true, new BigDecimal("3000.00"));
        assign(gNour, teachers.get("bennani"));
        assign(gAnas, teachers.get("idrissi"));
        atDate(start.minusDays(10), 15);
        agreements.sign(c.manager(), gNour, docs.signed(nour, gNour));
        agreements.sign(anas, gAnas, docs.signed(anas, gAnas));

        atDate(start.plusDays(15), 10);
        long r1 = internships.uploadReport(nour, gNour, "Rapport d'avancement n° 1", docs.progress(nour, gNour, 1));
        long r2 = internships.uploadReport(anas, gAnas, "Rapport d'avancement n° 1", docs.progress(anas, gAnas, 1));
        atDate(start.plusDays(18), 16);
        internships.comment(teachers.get("bennani"), gNour, r1, "Architecture claire. Ajouter le plan de tests des capteurs.");
        internships.comment(c.tutor(), gNour, r1, "Les mesures du site pilote sont disponibles.");
        internships.comment(teachers.get("idrissi"), gAnas, r2, "Préciser les indicateurs retenus pour le tableau de bord.");
        atDate(start.plusDays(32), 10);
        internships.uploadReport(nour, gNour, "Rapport d'avancement n° 2", docs.progress(nour, gNour, 2));
    }

    /** Cohorte PFE de février : catalogue ouvert, candidatures à tous les états et conventions en cours. */
    private void currentCohort() {
        LocalDate dl = anchor.plusDays(25);
        at(-32, 10, 0);
        long r1 = offer(co("atlas"), "Pipeline de données industrielles", OfferType.PFE, 5, anchor.plusDays(62), dl, 2,
                List.of("Java", "MySQL", "Kafka"), "IID");
        long r2 = offer(co("observatoire"), "Analyse des déplacements urbains", OfferType.PFE, 5, anchor.plusDays(67), dl.plusDays(3), 3,
                List.of("SQL", "Python", "Statistique"), "IID", "GI");
        long r3 = offer(co("cedre"), "Suivi des consommations énergétiques", OfferType.PFE, 4, anchor.plusDays(62), dl.plusDays(5), 1,
                List.of("Python", "Visualisation"), "IID", "GE");
        long r4 = offer(co("phosphore"), "Plateforme de maintenance prédictive", OfferType.PFE, 6, anchor.plusDays(55), dl, 2,
                List.of("Python", "Apprentissage automatique"), "IID");
        long r5 = offer(co("medina"), "Application mobile de suivi des expéditions", OfferType.PFE, 4, anchor.plusDays(60), dl, 2,
                List.of("React Native", "Spring Boot"), "GI");
        long r6 = offer(co("argane"), "Portail RH interne", OfferType.PFE, 4, anchor.plusDays(62), dl.plusDays(8), 2,
                List.of("React", "Java"), "GI", "IID");
        long r7 = offer(co("kasbah"), "Supervision d'un réseau d'accès radio", OfferType.PFE, 5, anchor.plusDays(70), dl.plusDays(10), 2,
                List.of("Réseaux", "Python", "Linux"), "GI", "RST");
        long r8 = offer(co("saphir"), "Jumeau numérique d'une ligne de production", OfferType.PFE, 6, anchor.plusDays(60), dl, 2,
                List.of("Automatisme", "Simulation"), "GE", "GPEE");
        long r9 = offer(co("ifrane"), "Entrepôt de données clients", OfferType.PFE, 5, anchor.plusDays(62), dl.plusDays(2), 1,
                List.of("SQL", "Airflow"), "IID");
        long r10 = offer(co("oasis"), "Optimisation d'un micro-réseau solaire", OfferType.PFE, 5, anchor.plusDays(65), dl.plusDays(6), 1,
                List.of("MATLAB", "Électronique de puissance"), "GE");
        long r11 = offer(co("kasbah"), "Sécurisation d'une infrastructure cloud", OfferType.PFE, 4, anchor.plusDays(62), dl.plusDays(4), 1,
                List.of("Linux", "Sécurité"), "GI");
        // Offre en attente de validation et offre refusée avec motif (démonstration de la modération).
        at(-3, 11, 0);
        long r12 = offers.create(co("saphir").manager(), input("Tableau de bord qualité", OfferType.PFE, 4, anchor.plusDays(70),
                dl.plusDays(12), co("saphir"), 1, List.of("Power BI", "SQL"), "IID", "GI"));
        offers.submit(co("saphir").manager(), r12);
        long r13 = offers.create(co("medina").manager(), input("Assistant de planification des tournées", OfferType.PFE, 4,
                anchor.plusDays(66), dl.plusDays(9), co("medina"), 1, List.of("Optimisation"), "GI"));
        offers.submit(co("medina").manager(), r13);
        at(-2, 9, 30);
        offers.review(coordInfo, r13, false, "Préciser les missions confiées et l'encadrement technique prévu.");
        offers.create(co("argane").manager(), input("Refonte du site vitrine", OfferType.STAGE_ETE, 2, anchor.plusDays(200),
                anchor.plusDays(150), co("argane"), 1, List.of("HTML", "CSS"), "GI"));

        // Candidatures.
        at(-24, 10, 0);
        Actor amine = st("Amine Ait Ali");
        long sR1 = apply(amine, r1);
        long sR2 = applyProfileCv(amine, r2);
        apply(amine, r4);
        long yR2 = apply(st("Youssef Benali"), r2);
        long yR1 = apply(st("Youssef Benali"), r1);
        long yR9 = apply(st("Youssef Benali"), r9);
        long iR1 = apply(st("Inès Rahmouni"), r1);
        apply(st("Inès Rahmouni"), r4);
        long iR3 = apply(st("Inès Rahmouni"), r3);
        long imR4 = apply(st("Imane Sqalli"), r4);
        long meR9 = apply(st("Mehdi Alaoui"), r9);
        long saR3 = apply(st("Sara Berrada"), r3);
        long ayR5 = apply(st("Ayoub Chakir"), r5);
        long raR5 = apply(st("Rania Lamrani"), r5);
        apply(st("Zakaria Moussaoui"), r6);
        long zR11 = apply(st("Zakaria Moussaoui"), r11);
        long hR6 = apply(st("Houda Naciri"), r6);
        apply(st("Houda Naciri"), r2);
        long bR11 = apply(st("Bilal Ziani"), r11);
        apply(st("Bilal Ziani"), r7);
        long kR7 = apply(st("Kenza Tazi"), r7);
        apply(st("Kenza Tazi"), r2);
        long reR7 = apply(st("Reda Haddad"), r7);
        apply(st("Reda Haddad"), r6);
        long yaR2 = apply(st("Yasmine Ouali"), r2);
        long haR8 = apply(st("Hamza Sebti"), r8);
        long mjR8 = apply(st("Meryem Jabri"), r8);
        apply(st("Meryem Jabri"), r10);
        long ibR10 = apply(st("Ilyas Bouzid"), r10);
        apply(st("Ilyas Bouzid"), r3);
        long caR8 = apply(st("Chaimae Ait Lahcen"), r8);
        apply(st("Chaimae Ait Lahcen"), r10);

        // Confirmations anciennes : conventions à divers états.
        at(-20, 9, 0);
        accept(imR4, 2);
        accept(meR9, 2);
        accept(saR3, 2);
        accept(ayR5, 2);
        accept(yaR2, 2);
        accept(haR8, 2);
        at(-18, 18, 0);
        long gImane = applications.confirm(st("Imane Sqalli"), imR4).agreementId();
        long gMehdi = applications.confirm(st("Mehdi Alaoui"), meR9).agreementId();
        long gSara = applications.confirm(st("Sara Berrada"), saR3).agreementId();
        long gAyoub = applications.confirm(st("Ayoub Chakir"), ayR5).agreementId();
        long gYasmine = applications.confirm(st("Yasmine Ouali"), yaR2).agreementId();
        long gHamza = applications.confirm(st("Hamza Sebti"), haR8).agreementId();
        Co obs = co("observatoire");
        // Ayoub : convention signée (début dans deux mois), encadrant affecté.
        at(-15, 10, 0);
        completeAndValidate(co("medina"), gAyoub, "Application mobile de suivi des expéditions", false, null);
        assign(gAyoub, teachers.get("bennani"));
        at(-12, 15, 0);
        agreements.sign(st("Ayoub Chakir"), gAyoub, docs.signed(st("Ayoub Chakir"), gAyoub));
        // Sara : validée, encadrant affecté, signature attendue.
        at(-11, 10, 0);
        completeAndValidate(co("cedre"), gSara, "Suivi des consommations énergétiques d'un parc tertiaire", true,
                new BigDecimal("2500.00"));
        assign(gSara, teachers.get("chraibi"));
        // Candidatures en cours de traitement.
        at(-10, 9, 0);
        applications.review(co("observatoire").manager(), yR2);
        applications.review(co("atlas").manager(), yR1);
        applications.review(co("atlas").manager(), iR1);
        applications.review(co("kasbah").manager(), zR11);
        applications.review(co("kasbah").manager(), reR7);
        applications.review(co("oasis").manager(), ibR10);
        reject(yR9, "Le poste a été pourvu par un profil spécialisé en ingénierie des données.");
        reject(bR11, "Compétences en sécurité système insuffisantes pour ce sujet.");
        reject(caR8, "Nous privilégions une spécialisation en automatisme.");
        applications.withdraw(st("Inès Rahmouni"), iR3);
        // Yasmine : refusée au premier tour, à corriger par l'entreprise.
        at(-9, 10, 0);
        complete(obs, gYasmine, "Analyse des déplacements urbains", false, null);
        agreements.submit(obs.manager(), gYasmine);
        at(-8, 14, 0);
        agreements.decide(coordInfo, gYasmine, false, "Missions trop générales : préciser les livrables et le calendrier.");
        // Mehdi et Hamza : soumises, à valider par la coordination. Imane : brouillon à compléter (moment 3).
        at(-6, 11, 0);
        complete(co("ifrane"), gMehdi, "Entrepôt de données clients et qualité", true, new BigDecimal("4000.00"));
        agreements.submit(co("ifrane").manager(), gMehdi);
        complete(co("saphir"), gHamza, "Jumeau numérique d'une ligne d'embouteillage", true, new BigDecimal("3200.00"));
        agreements.submit(co("saphir").manager(), gHamza);
        at(-5, 10, 0);
        interview(co("observatoire"), yR2, anchor.plusDays(2), 14, 30, "Siège de l'Observatoire, Rabat", null);
        interview(co("medina"), raR5, anchor.plusDays(3), 10, 0, null, "https://visio.stageensa.example/medina-rania");
        interview(co("argane"), hR6, anchor.plusDays(4), 11, 0, null, "https://visio.stageensa.example/argane-houda");
        interview(co("saphir"), mjR8, anchor.plusDays(2), 9, 30, "Usine de Kénitra", null);
        at(-3, 16, 0);
        accept(kR7, 1);
        // Amine : deux propositions acceptées, à confirmer (moment 2).
        at(-2, 11, 0);
        accept(sR1, 1);
        at(-1, 15, 0);
        accept(sR2, 1);
    }

    private void summerOffers() {
        at(-21, 10, 0);
        LocalDate summer = anchor.plusDays(205);
        LocalDate dl = anchor.plusDays(150);
        long e1 = offer(co("atlas"), "Développement d'outils internes", OfferType.STAGE_ETE, 2, summer, dl, 3,
                List.of("Java", "Git"), "IID", "GI");
        long e2 = offer(co("ifrane"), "Assistant analyste de données", OfferType.STAGE_ETE, 2, summer, dl, 2,
                List.of("SQL", "Excel"), "IID");
        long e3 = offer(co("kasbah"), "Support réseau et téléphonie", OfferType.STAGE_ETE, 3, summer, dl, 2,
                List.of("Réseaux", "VoIP"), "RST", "GI");
        long e4 = offer(co("saphir"), "Découverte des métiers de la maintenance", OfferType.STAGE_INITIATION, 1, summer, dl, 2,
                List.of("Maintenance"), "GE", "GI");
        long e5 = offer(co("medina"), "Stage ouvrier en logistique", OfferType.STAGE_INITIATION, 1, summer, dl, 3,
                List.of("Logistique"), "GI", "IID");
        offer(co("cedre"), "Audit énergétique de bâtiments", OfferType.STAGE_ETE, 2, summer, dl, 1,
                List.of("Thermique", "Mesures"), "GE");
        at(-14, 11, 0);
        apply(st("Hajar Mernissi"), e1);
        long hE2 = apply(st("Hajar Mernissi"), e2);
        long yE1 = apply(st("Yassine Belhaj"), e1);
        apply(st("Yassine Belhaj"), e5);
        apply(st("Oumaima Saidi"), e2);
        apply(st("Oumaima Saidi"), e1);
        long aE5 = apply(st("Achraf Daoudi"), e5);
        apply(st("Achraf Daoudi"), e2);
        apply(st("Ghita Skalli"), e1);
        apply(st("Ghita Skalli"), e2);
        apply(st("Ismail Chafik"), e5);
        apply(st("Ismail Chafik"), e4);
        apply(st("Nada Filali"), e1);
        long nE3 = apply(st("Nada Filali"), e3);
        apply(st("Karim Essaidi"), e4);
        apply(st("Karim Essaidi"), e5);
        long lE5 = apply(st("Lamia Tounsi"), e5);
        apply(st("Lamia Tounsi"), e1);
        apply(st("Adam Kabbaj"), e3);
        long sbE3 = apply(st("Salma Benjelloun"), e3);
        apply(st("Taha Rifai"), e3);
        at(-7, 10, 0);
        applications.review(co("atlas").manager(), yE1);
        applications.review(co("kasbah").manager(), nE3);
        applications.withdraw(st("Lamia Tounsi"), lE5);
        interview(co("ifrane"), hE2, anchor.plusDays(5), 15, 0, null, "https://visio.stageensa.example/ifrane-hajar");
        interview(co("kasbah"), sbE3, anchor.plusDays(6), 10, 30, "Agence de Tanger", null);
        at(-4, 9, 0);
        accept(aE5, 1);
    }

    // ------------------------------------------------------------------ aides

    private Actor coordinator(String email, String name, String... programCodes) {
        jdbc.update("""
                INSERT INTO account (email, email_normalized, password_hash, role, full_name, active, created_at)
                VALUES (?, ?, ?, 'COORDINATEUR', ?, 1, ?)""", email, email, encoder.encode(password), name,
                Sql.utc(clock.instant()));
        long id = jdbc.queryForObject("SELECT id FROM account WHERE email = ?", Long.class, email);
        for (String code : programCodes) {
            jdbc.update("INSERT INTO coordinator_program (account_id, program_id) VALUES (?, ?)", id, program(code));
        }
        return new Actor(id, Role.COORDINATEUR, name, email);
    }

    /** Insère l'année 2025-2026 (paramètres recopiés) et la rend courante le temps de rejouer son historique. */
    private long openPreviousYear(long currentYear) {
        jdbc.update("""
                INSERT INTO academic_year (label, first_year, starts_on, ends_on, status, is_current)
                VALUES ('2025-2026', 2025, '2025-09-01', '2026-08-31', 'ACTIVE', 0)""");
        long id = jdbc.queryForObject("SELECT id FROM academic_year WHERE label = '2025-2026'", Long.class);
        jdbc.update("""
                INSERT INTO rule_parameter (year_id, param_key, param_value, version_no, changed_by, changed_at)
                SELECT ?, param_key, param_value, 1, NULL, changed_at FROM rule_parameter WHERE year_id = ?""", id, currentYear);
        setCurrent(id, currentYear);
        return id;
    }

    private void setCurrent(long yearId, long previous) {
        jdbc.update("UPDATE academic_year SET is_current = 0 WHERE id = ?", previous);
        jdbc.update("UPDATE academic_year SET is_current = 1 WHERE id = ?", yearId);
    }

    // Ce composant est exclusivement chargé en profil demo, pendant la suspension des envois.
    private void initializeDemoPassword(long id) {
        var schoolTime = new ma.ensa.stageensa.shared.time.SchoolTime(clock, zone);
        jdbc.update("""
                UPDATE account_token t JOIN mail_outbox m ON m.account_token_id = t.id
                SET t.used_at = ?, m.body = '[contenu sensible effacé]', m.status = 'ECHEC',
                    m.last_error = 'Compte de démonstration'
                WHERE t.account_id = ? AND t.used_at IS NULL""", java.sql.Timestamp.from(schoolTime.now()), id);
        jdbc.update("UPDATE account SET password_hash = ?, password_changed_at = ? WHERE id = ?",
                encoder.encode(password), java.sql.Timestamp.from(schoolTime.now()), id);
    }

    private void teacher(String key, String name, String department) {
        long id = accounts.createTeacher(coordInfo, new AccountDtos.TeacherCreation(name, email(name.replace("Pr. ", ""),
                "ens"), department));
        initializeDemoPassword(id);
        teachers.put(key, new Actor(id, Role.ENSEIGNANT, name, email(name.replace("Pr. ", ""), "ens")));
    }

    private void company(String key, String name, String sector, String city, String manager, String title, String tutor) {
        String managerEmail = "rh@" + key + ".stageensa.example";
        long managerId = accounts.registerCompany(new AccountDtos.CompanyRegistration(name, sector, city, manager, title,
                managerEmail, password));
        long companyId = companyOf(managerId);
        accounts.decideCompany(coordInfo, companyId, true, null);
        Actor m = new Actor(managerId, Role.ENTREPRISE, manager, managerEmail);
        String tutorEmail = "tuteur@" + key + ".stageensa.example";
        long tutorId = accounts.addTutor(m, new AccountDtos.TutorCreation(tutor, tutorEmail, "Ingénieur encadrant"));
        initializeDemoPassword(tutorId);
        companies.put(key, new Co(key, companyId, m, new Actor(tutorId, Role.ENTREPRISE, tutor, tutorEmail), city));
    }

    /** Adresses de connexion fixées à la main lorsqu'elles ne suivent pas la règle prénom.nom. */
    private static final Map<String, String> LOGINS = Map.of("Amine Ait Ali", "amine.aitali@etu.stageensa.example");

    private Actor student(String name, String programCode, int level) {
        studentSeq++;
        String email = LOGINS.getOrDefault(name, email(name, "etu"));
        long id = accounts.registerStudent(new AccountDtos.StudentRegistration(name, email, password,
                "D" + (programCode.equals("IID") ? "13" : programCode.equals("GI") ? "14" : "15") + String.format("%05d", studentSeq),
                programCode, level));
        return new Actor(id, Role.ETUDIANT, name, email);
    }

    private static String email(String name, String domain) {
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase()
                .replaceAll("[^a-z ]", " ").trim().replaceAll("\\s+", ".");
        return ascii + "@" + domain + ".stageensa.example";
    }

    private long offer(Co c, String title, OfferType type, int months, LocalDate start, LocalDate deadline, int places,
                       List<String> skills, String... programCodes) {
        long id = offers.create(c.manager(), input(title, type, months, start, deadline, c, places, skills, programCodes));
        offers.submit(c.manager(), id);
        Set<Actor> deciders = new LinkedHashSet<>();
        for (String code : programCodes) {
            deciders.add(code.equals("IID") || code.equals("GI") ? coordInfo : coordGenie);
        }
        for (Actor d : deciders) {
            offers.review(d, id, true, null);
        }
        return id;
    }

    private OfferDtos.OfferInput input(String title, OfferType type, int months, LocalDate start, LocalDate deadline, Co c,
                                       int places, List<String> skills, String... programCodes) {
        String description = "Au sein de l'équipe " + c.key() + ", le ou la stagiaire contribue au projet « " + title
                + " » : analyse du besoin, conception, réalisation et restitution. Offre fictive de démonstration.";
        return new OfferDtos.OfferInput(title, description, "Encadrement par un ingénieur de l'équipe ; poste sur site.",
                type, months, start, deadline, c.city(), "Site principal", places,
                java.util.Arrays.stream(programCodes).map(this::program).toList(), skills);
    }

    private long apply(Actor student, long offerId) {
        return applications.apply(student, offerId, "Votre offre correspond à mon projet professionnel.",
                docs.cv("cv", student), false, docs.letter(student, offerId));
    }

    private long applyProfileCv(Actor student, long offerId) {
        return applications.apply(student, offerId, "Je souhaite rejoindre l'équipe sur ce sujet.", null, true,
                docs.letter(student, offerId));
    }

    /**
     * Examen, entretien une heure plus tard puis acceptation après l'entretien, au nom du responsable de l'offre.
     * {@code days} est conservé pour lisibilité des appels (délai indicatif entre candidature et décision).
     */
    private void accept(long applicationId, int days) {
        Actor manager = managerOfApplication(applicationId);
        Instant t = clock.instant();
        applications.review(manager, applicationId);
        applications.scheduleInterview(manager, applicationId, t.plusSeconds(3_600L), "Entretien sur site", null);
        Instant after = t.plusSeconds(7_200L);
        Instant limit = Instant.now().minusSeconds(60);
        clock.set(after.isAfter(limit) ? limit : after);
        applications.accept(manager, applicationId);
        clock.set(t);
    }

    /** Refus motivé : la candidature passe par l'examen et l'entretien (RG18). */
    private void reject(long applicationId, String reason) {
        Actor manager = managerOfApplication(applicationId);
        String status = jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, applicationId);
        if ("SOUMISE".equals(status)) {
            applications.review(manager, applicationId);
            status = "EN_EXAMEN";
        }
        if ("EN_EXAMEN".equals(status)) {
            applications.scheduleInterview(manager, applicationId, clock.instant().plusSeconds(3_600L), null,
                    "https://visio.stageensa.example/entretien");
        }
        applications.reject(manager, applicationId, reason);
    }

    private void interview(Co c, long applicationId, LocalDate day, int h, int m, String location, String link) {
        String status = jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, applicationId);
        if ("SOUMISE".equals(status)) {
            applications.review(c.manager(), applicationId);
        }
        applications.scheduleInterview(c.manager(), applicationId, atDate(day, h, m), location, link);
    }

    private void rejectPending(long... offerIds) {
        for (long offerId : offerIds) {
            for (long app : jdbc.queryForList("SELECT id FROM application WHERE offer_id = ? AND status IN ('SOUMISE','EN_EXAMEN')",
                    Long.class, offerId)) {
                reject(app, "Candidature non retenue : places pourvues.");
            }
        }
    }

    private void complete(Co c, long agreementId, String subject, boolean stipend, BigDecimal amount) {
        agreements.complete(c.manager(), agreementId, c.tutor().id(), subject,
                "1. Analyse de l'existant et cadrage.\n2. Conception et réalisation.\n3. Tests, documentation et restitution.",
                stipend, amount);
    }

    private void completeAndValidate(Co c, long agreementId, String subject, boolean stipend, BigDecimal amount) {
        complete(c, agreementId, subject, stipend, amount);
        agreements.submit(c.manager(), agreementId);
        agreements.decide(coordinatorOfAgreement(agreementId), agreementId, true, null);
    }

    private void assign(long agreementId, Actor teacher) {
        supervisions.assign(coordinatorOfAgreement(agreementId), agreementId, teacher.id());
        supervisionLoad.merge(teacher.id(), 1, Integer::sum);
    }

    private void progressReports(Actor s, long g, Co c, Actor sup, LocalDate start, LocalDate end, int k) {
        LocalDate d = start.plusDays(20);
        int n = 1;
        while (d.isBefore(end.minusDays(5)) && n <= 4) {
            atDate(d, 10 + k);
            long r = internships.uploadReport(s, g, "Rapport d'avancement n° " + n, docs.progress(s, g, n));
            atDate(d.plusDays(3), 16 + k);
            internships.comment(sup, g, r, n == 1 ? "Cadrage clair. Préciser les jalons et les risques."
                    : "Avancement conforme ; consolider la partie validation.");
            if (n % 2 == 1) {
                internships.comment(c.tutor(), g, r, "Les retours de l'équipe sont positifs.");
            }
            d = d.plusDays(30);
            n++;
        }
    }

    private void evaluate(Actor tutor, long g, int[] scores, String comment) {
        List<Long> criteria = jdbc.queryForList("SELECT id FROM criterion WHERE active = 1 ORDER BY position", Long.class);
        Map<Long, BigDecimal> map = new LinkedHashMap<>();
        for (int i = 0; i < criteria.size(); i++) {
            map.put(criteria.get(i), BigDecimal.valueOf(scores[i % scores.length]));
        }
        internships.evaluate(tutor, g, map, comment);
    }

    private Actor coordinatorOfAgreement(long agreementId) {
        String code = jdbc.queryForObject("""
                SELECT p.code FROM agreement g JOIN enrollment e ON e.student_id = g.student_id AND e.year_id = g.year_id
                JOIN program p ON p.id = e.program_id WHERE g.id = ?""", String.class, agreementId);
        return code.equals("IID") || code.equals("GI") ? coordInfo : coordGenie;
    }

    private Actor managerOfApplication(long applicationId) {
        long companyId = jdbc.queryForObject("SELECT o.company_id FROM application a JOIN offer o ON o.id = a.offer_id WHERE a.id = ?",
                Long.class, applicationId);
        return companies.values().stream().filter(c -> c.companyId() == companyId).findFirst().orElseThrow().manager();
    }

    private Co companyOfAgreement(long agreementId) {
        long companyId = jdbc.queryForObject("SELECT company_id FROM agreement WHERE id = ?", Long.class, agreementId);
        return companies.values().stream().filter(c -> c.companyId() == companyId).findFirst().orElseThrow();
    }

    private String subjectOf(long agreementId) {
        return jdbc.queryForObject("SELECT o.title FROM agreement g JOIN application a ON a.id = g.application_id "
                + "JOIN offer o ON o.id = a.offer_id WHERE g.id = ?", String.class, agreementId);
    }

    private List<Long> ids(String... keys) {
        return java.util.Arrays.stream(keys).map(k -> teachers.get(k).id()).toList();
    }

    private Co co(String key) {
        return companies.get(key);
    }

    private Actor st(String name) {
        return students.get(name);
    }

    private long program(String code) {
        return jdbc.queryForObject("SELECT id FROM program WHERE code = ?", Long.class, code);
    }

    private long room(String code) {
        return jdbc.queryForObject("SELECT id FROM room WHERE code = ?", Long.class, code);
    }

    private long companyOf(long memberId) {
        return jdbc.queryForObject("SELECT company_id FROM company_member WHERE account_id = ?", Long.class, memberId);
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0 : n;
    }

    private Instant atDate(LocalDate date, int hour, int minute) {
        return date.atTime(hour, minute).atZone(zone).toInstant();
    }

    private void atDate(LocalDate date, int hour) {
        clock.set(atDate(date, hour, 0));
    }

    /** Fixe l'horloge à anchor + {@code days} jours, sans jamais dépasser l'heure réelle. */
    private void at(int days, int hour, int minute) {
        Instant target = atDate(anchor.plusDays(days), hour, minute);
        Instant now = Instant.now();
        clock.set(target.isAfter(now) ? now.minusSeconds(60) : target);
    }

    private void abs(LocalDate date, int hour, int minute) {
        clock.set(atDate(date, hour, minute));
    }
}
