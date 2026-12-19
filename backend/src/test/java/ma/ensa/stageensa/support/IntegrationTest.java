package ma.ensa.stageensa.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.accounts.AccountService;
import ma.ensa.stageensa.agreements.AgreementService;
import ma.ensa.stageensa.applications.ApplicationService;
import ma.ensa.stageensa.internships.SupervisionService;
import ma.ensa.stageensa.offers.OfferDtos;
import ma.ensa.stageensa.offers.OfferService;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.shared.pdf.PdfService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base des tests d'intégration sur MySQL (base dédiée stageensa_test). Le schéma est recréé par Flyway
 * (clean + migrate) au début de chaque classe : chaque classe part des seules données de référence.
 * Toutes les données créées sont fictives (domaine réservé .example).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(IntegrationTest.ClockConfig.class)
public abstract class IntegrationTest {

    public static final ZoneId SCHOOL = ZoneId.of("Africa/Casablanca");
    public static final String PASSWORD = fixtureSecret();

    public static String fixtureSecret() {
        byte[] data = new byte[32];
        new java.security.SecureRandom().nextBytes(data);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
    /** 1er octobre 2026, 9 h à Casablanca : année 2026-2027 en cours. */
    public static final Instant T0 = LocalDate.of(2026, 10, 1).atTime(9, 0).atZone(SCHOOL).toInstant();

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static Class<?> preparedFor;

    @TestConfiguration
    public static class ClockConfig {
        @Bean
        @Primary
        public MutableClock testClock() {
            return new MutableClock(T0);
        }
    }

    @Autowired protected ma.ensa.stageensa.accounts.TokenService tokens;
    @Autowired protected MutableClock clock;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected Flyway flyway;
    @Autowired protected AccountService accounts;
    @Autowired protected OfferService offers;
    @Autowired protected ApplicationService applications;
    @Autowired protected AgreementService agreements;
    @Autowired protected SupervisionService supervisions;
    @Autowired protected PdfService pdf;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected Clock injectedClock;

    protected Actor coordinator;

    @BeforeEach
    void prepareDatabase() {
        if (preparedFor != getClass()) {
            String schema = jdbc.queryForObject("SELECT DATABASE()", String.class);
            if (schema == null || !schema.endsWith("_test")) {
                throw new IllegalStateException("Base de test dédiée requise avant le nettoyage.");
            }
            flyway.clean();
            flyway.migrate();
            preparedFor = getClass();
            clock.set(T0);
            accounts.bootstrapCoordinator("coordination@stageensa.example", PASSWORD, "Coordination Test");
            onFreshDatabase();
        }
        clock.set(T0);
        Long id = jdbc.queryForObject("SELECT id FROM account WHERE email = 'coordination@stageensa.example'", Long.class);
        coordinator = new Actor(id, Role.COORDINATEUR, "Coordination Test", "coordination@stageensa.example");
    }
    private void initializeFixture(long id) {
        tokens.revoke(id, null);
        jdbc.update("UPDATE account SET password_hash = ?, password_changed_at = ? WHERE id = ?",
                encoder.encode(PASSWORD), java.sql.Timestamp.from(clock.instant()), id);
    }


    /** Point d'extension appelé une fois par classe, après la recréation du schéma. */
    protected void onFreshDatabase() {
    }

    protected static int seq() {
        return SEQ.incrementAndGet();
    }

    protected static Instant at(LocalDate date, int hour, int minute) {
        return date.atTime(hour, minute).atZone(SCHOOL).toInstant();
    }

    protected void setToday(LocalDate date) {
        clock.set(at(date, 9, 0));
    }

    protected long programId(String code) {
        return jdbc.queryForObject("SELECT id FROM program WHERE code = ?", Long.class, code);
    }

    // ------------------------------------------------------------- comptes

    protected Actor student(String programCode, int level) {
        int n = seq();
        String email = "etudiant" + n + "@etu.stageensa.example";
        String name = "Étudiant Fictif " + n;
        long id = accounts.registerStudent(new AccountDtos.StudentRegistration(name, email, PASSWORD,
                "T" + String.format("%07d", n), programCode, level));
        return new Actor(id, Role.ETUDIANT, name, email);
    }

    /** Responsable d'une entreprise validée. */
    protected Actor company(String city, String sector) {
        int n = seq();
        String email = "rh" + n + "@entreprise.stageensa.example";
        String name = "Responsable Fictif " + n;
        long id = accounts.registerCompany(new AccountDtos.CompanyRegistration("Entreprise Fictive " + n, sector, city,
                name, "RH", email, PASSWORD));
        long companyId = companyOf(id);
        accounts.decideCompany(coordinator, companyId, true, null);
        return new Actor(id, Role.ENTREPRISE, name, email);
    }

    protected long companyOf(long memberId) {
        return jdbc.queryForObject("SELECT company_id FROM company_member WHERE account_id = ?", Long.class, memberId);
    }

    protected Actor tutor(Actor manager) {
        int n = seq();
        String email = "tuteur" + n + "@entreprise.stageensa.example";
        String name = "Tuteur Fictif " + n;
        long id = accounts.addTutor(manager, new AccountDtos.TutorCreation(name, email, "Ingénieur"));
        initializeFixture(id);
        return new Actor(id, Role.ENTREPRISE, name, email);
    }

    protected Actor teacher() {
        int n = seq();
        String email = "enseignant" + n + "@ens.stageensa.example";
        String name = "Enseignant Fictif " + n;
        long id = accounts.createTeacher(coordinator, new AccountDtos.TeacherCreation(name, email, "Informatique"));
        initializeFixture(id);
        return new Actor(id, Role.ENSEIGNANT, name, email);
    }

    /** Coordinateur restreint à certaines filières (RG6). */
    protected Actor coordinatorOf(String... programCodes) {
        int n = seq();
        String email = "coord" + n + "@stageensa.example";
        String name = "Coordinateur Fictif " + n;
        jdbc.update("""
                INSERT INTO account (email, email_normalized, password_hash, role, full_name, active, created_at)
                VALUES (?, ?, ?, 'COORDINATEUR', ?, 1, UTC_TIMESTAMP(6))""", email, email, encoder.encode(PASSWORD), name);
        long id = jdbc.queryForObject("SELECT id FROM account WHERE email = ?", Long.class, email);
        for (String code : programCodes) {
            jdbc.update("INSERT INTO coordinator_program (account_id, program_id) VALUES (?, ?)", id, programId(code));
        }
        return new Actor(id, Role.COORDINATEUR, name, email);
    }

    // -------------------------------------------------------------- offres

    protected long publishedOffer(Actor manager, OfferType type, int places, LocalDate start, int months,
                                  LocalDate deadline, String... programCodes) {
        List<Long> programs = java.util.Arrays.stream(programCodes).map(this::programId).toList();
        long id = offers.create(manager, new OfferDtos.OfferInput("Offre fictive " + seq(), "Description fictive.",
                null, type, months, start, deadline, "Khouribga", "Site fictif", places, programs, List.of("Java", "SQL")));
        offers.submit(manager, id);
        offers.review(coordinator, id, true, null);
        return id;
    }

    /** PFE ouvert à IID : début 2027-02-01, 4 mois, date limite 2026-12-15. */
    protected long pfeOffer(Actor manager, int places) {
        return publishedOffer(manager, OfferType.PFE, places, LocalDate.of(2027, 2, 1), 4, LocalDate.of(2026, 12, 15),
                "IID");
    }

    // -------------------------------------------------------- candidatures

    protected MockMultipartFile pdfFile(String field, String title) {
        return new MockMultipartFile(field, title + ".pdf", "application/pdf", pdf.simple(title, "Pièce fictive de test."));
    }

    protected long apply(Actor student, long offerId) {
        return applications.apply(student, offerId, "Message fictif", pdfFile("cv", "CV fictif"), false,
                pdfFile("letter", "Lettre fictive"));
    }

    /** Candidature menée jusqu'à l'acceptation (examen, entretien, acceptation). */
    protected long acceptedApplication(Actor manager, Actor student, long offerId) {
        long app = apply(student, offerId);
        applications.review(manager, app);
        applications.scheduleInterview(manager, app, clock.instant().plusSeconds(86_400), "Salle fictive", null);
        applications.accept(manager, app);
        return app;
    }

    /** Parcours complet jusqu'à la convention signée avec encadrant ; renvoie l'ID de convention. */
    protected long signedAgreement(Actor manager, Actor tutor, Actor student, Actor supervisor, long offerId) {
        long app = acceptedApplication(manager, student, offerId);
        long agreementId = applications.confirm(student, app).agreementId();
        agreements.complete(manager, agreementId, tutor.id(), "Sujet fictif", "Missions fictives.", false, null);
        agreements.submit(manager, agreementId);
        agreements.decide(coordinator, agreementId, true, null);
        supervisions.assign(coordinator, agreementId, supervisor.id());
        agreements.sign(manager, agreementId, pdfFile("file", "Convention signée fictive"));
        return agreementId;
    }

    protected long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
