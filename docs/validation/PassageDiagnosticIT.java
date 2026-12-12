package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import ma.ensa.stageensa.agreements.AgreementService;
import ma.ensa.stageensa.applications.ApplicationQueries;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.offers.OfferDtos;
import ma.ensa.stageensa.offers.OfferQueries;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.reporting.YearAdminService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.config.AppProperties;
import ma.ensa.stageensa.shared.notify.MailDispatcher;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Observations du 12 décembre 2026, sur une COPIE du backend et une base MySQL jetable.
 * IntegrationTest réinitialise son schéma. Lire les lignes OBS dans la sortie.
 * Chaque assertion vérifie le montage du cas, sans figer une anomalie comme résultat attendu.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PassageDiagnosticIT extends IntegrationTest {
    @Autowired ReportingQueries reporting;
    @Autowired YearAdminService yearAdmin;
    @Autowired ApplicationQueries applicationQueries;
    @Autowired OfferQueries offerQueries;
    @Autowired InternshipService internships;
    @Autowired DefenseService defenses;
    @Autowired ParameterService parameters;
    @Autowired NotificationService notifications;
    @Autowired SchoolTime time;
    @Autowired AppProperties properties;
    @Autowired TransactionTemplate tx;

    @Test @Order(1)
    void deuxDistributeursUnCourrielSimule() throws Exception {
        tx.executeWithoutResult(s -> notifications.notify(coordinator.id(), "diagnostic:mail", "Test", "Observation", null));
        assertThat(count("SELECT COUNT(*) FROM mail_outbox WHERE status='EN_ATTENTE'")).isEqualTo(1);
        var attempts = new AtomicInteger();
        var both = new CountDownLatch(2);
        // Aucune connexion réseau. On attend le deuxième appel au niveau de l'envoi.
        var sender = new JavaMailSenderImpl() {
            @Override public void send(SimpleMailMessage message) { capture(); }
            @Override public void send(SimpleMailMessage... messages) { for (var ignored : messages) capture(); }
            private void capture() {
                attempts.incrementAndGet();
                both.countDown();
                try { both.await(3, TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }
        };
        var dispatch = new MailDispatcher(jdbc, sender, time, properties);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(dispatch::dispatchDue);
            var second = pool.submit(dispatch::dispatchDue);
            int total = first.get(8, TimeUnit.SECONDS).sent() + second.get(8, TimeUnit.SECONDS).sent();
            System.out.printf("OBS D01 simulatedCalls=%d reportedSent=%d rowsSent=%d%n", attempts.get(), total,
                    count("SELECT COUNT(*) FROM mail_outbox WHERE status='ENVOYE'"));
        }
    }

    @Test @Order(2)
    void votePartiel() {
        Actor m = company("Rabat", "Conseil");
        Actor iid = coordinatorOf("IID");
        long id = offers.create(m, new OfferDtos.OfferInput("Stage commun", "Mission", null, OfferType.PFE, 4,
                LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 15), "Rabat", "Bureau", 1,
                List.of(programId("IID"), programId("GI")), List.of("Java")));
        offers.submit(m, id);
        offers.review(iid, id, true, null);
        System.out.printf("OBS D02 iidDashboard=%d iidQueue=%d%n",
                reporting.coordinator(iid, null, programId("IID")).pendingOffers(),
                offerQueries.pendingForCoordinator(iid).size());
    }

    @Test @Order(3)
    void expirationAvantLeJob() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long first = acceptedApplication(m, s, pfeOffer(m, 1));
        clock.advance(Duration.ofDays(7));
        String before = applicationQueries.mine(s).getFirst().status();
        int displayed = reporting.student(s).proposals().size();
        long second = acceptedApplication(m, s, pfeOffer(m, 1));
        applications.confirm(s, second);
        String after = jdbc.queryForObject("SELECT status FROM application WHERE id=?", String.class, first);
        System.out.printf("OBS D03 dashboard=%d before=%s afterOtherConfirmation=%s%n", displayed, before, after);
    }

    private long initiation(Actor m) {
        return publishedOffer(m, OfferType.STAGE_INITIATION, 1, LocalDate.of(2027, 1, 1), 1,
                LocalDate.of(2026, 12, 15), "IID");
    }

    private void evaluate(Actor tutor, long agreement, int value) {
        var scores = new LinkedHashMap<Long, BigDecimal>();
        jdbc.queryForList("SELECT id FROM criterion WHERE active=1", Long.class)
                .forEach(id -> scores.put(id, BigDecimal.valueOf(value)));
        assertThat(internships.evaluate(tutor, agreement, scores, null)).isEqualByComparingTo(BigDecimal.valueOf(value));
    }

    @Test @Order(4)
    void resultatHorsPfe() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 2), t = tutor(m);
        long agreement = signedAgreement(m, t, s, teacher(), initiation(m));
        setToday(LocalDate.of(2027, 2, 2));
        evaluate(t, agreement, 15);
        var d = reporting.student(s);
        System.out.printf("OBS D04 tutor=15 finalGrade=%s mention=%s defense=%s%n", d.finalGrade(), d.mention(), d.defenseId());
    }

    @Test @Order(5)
    void deuxTypesLaMemeAnnee() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5), t = tutor(m), sup = teacher();
        long first = signedAgreement(m, t, s, sup, initiation(m));
        long second = signedAgreement(m, t, s, sup, pfeOffer(m, 1));
        var d = reporting.student(s);
        System.out.printf("OBS D05 agreements=%d firstId=%d secondId=%d dashboardId=%s reportDeadlines=%d%n",
                count("SELECT COUNT(*) FROM agreement WHERE student_id=? AND status='SIGNEE'", s.id()),
                first, second, d.agreementId(), d.deadlines().stream().filter(x -> x.kind().equals("RAPPORT")).count());
    }

    record Case(Actor student, Actor manager, Actor tutor, Actor supervisor, Actor president, Actor member,
                long agreement, long defense, Instant start) {}

    private long room(String code) {
        return jdbc.queryForObject("SELECT id FROM room WHERE code=?", Long.class, code);
    }

    private Case planned(int juneDay) {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5), t = tutor(m);
        Actor sup = teacher(), p = teacher(), juror = teacher();
        long a = signedAgreement(m, t, s, sup, pfeOffer(m, 1));
        setToday(LocalDate.of(2027, 5, 27));
        internships.uploadFinalReport(s, a, "Rapport final", pdfFile("file", "Rapport final"));
        long d = defenses.constituteJury(coordinator, a, List.of(sup.id(), p.id(), juror.id()), p.id());
        var start = at(LocalDate.of(2027, 6, juneDay), 10, 0);
        defenses.schedule(coordinator, d, room("A101"), start);
        return new Case(s, m, t, sup, p, juror, a, d, start);
    }

    @Test @Order(6)
    void nouvelleSalleMemeHeure() {
        Case c = planned(10);
        defenses.schedule(coordinator, c.defense(), room("A102"), c.start());
        assertThat(count("SELECT COUNT(*) FROM room_booking WHERE defense_id=? AND room_id=?", c.defense(), room("A102"))).isOne();
        String key = "defense:" + c.defense() + ":slot:%";
        System.out.printf("OBS D06 booked=A102 notificationsA101=%d notificationsA102=%d%n",
                count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ? AND body LIKE '%A101%'", key),
                count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ? AND body LIKE '%A102%'", key));
    }

    @Test @Order(7)
    void changementEncadrantApresPlanification() {
        Case c = planned(11);
        Actor replacement = teacher();
        supervisions.assign(coordinator, c.agreement(), replacement.id());
        long active = count("SELECT COUNT(*) FROM supervision WHERE agreement_id=? AND teacher_id=? AND ended_at IS NULL",
                c.agreement(), replacement.id());
        long juror = count("SELECT COUNT(*) FROM jury_member WHERE defense_id=? AND teacher_id=?", c.defense(), replacement.id());
        System.out.printf("OBS D07 activeNewSupervisor=%d newSupervisorInJury=%d%n", active, juror);
    }

    @Test @Order(8)
    void prolongationApresPlanification() {
        Case c = planned(12);
        long request = agreements.requestAmendment(c.manager(), c.agreement(),
                new AgreementService.AmendmentInput("Prolongation fictive", LocalDate.of(2027, 6, 30), null, null, null, null));
        agreements.decideAmendment(coordinator, c.agreement(), request, true, null);
        LocalDate end = jdbc.queryForObject("SELECT end_date FROM agreement WHERE id=?", java.sql.Date.class, c.agreement()).toLocalDate();
        var d = defenses.read(c.defense(), false);
        System.out.printf("OBS D08 agreementEnd=%s defense=%s status=%s%n", end, time.dateOf(d.startsAt()), d.status());
    }

    @Test @Order(9)
    void rectificationApresChangementDeRegles() {
        Case c = planned(15);
        clock.set(c.start().plusSeconds(3600));
        evaluate(c.tutor(), c.agreement(), 10);
        for (Actor j : List.of(c.supervisor(), c.president(), c.member())) {
            defenses.enterGrade(j, c.defense(), BigDecimal.valueOf(20));
        }
        defenses.validateMinutes(coordinator, c.defense());
        long year = defenses.read(c.defense(), false).yearId();
        parameters.update(coordinator, year, Map.of("grade.juryWeight", 50, "grade.tutorWeight", 50));
        long amend = defenses.requestGradeAmendment(c.member(), c.defense(), BigDecimal.valueOf(17), "Erreur de saisie");
        defenses.decideGradeAmendment(coordinator, c.defense(), amend, true, null);
        var versions = jdbc.queryForList("SELECT version_no, jury_weight, tutor_weight, final_grade FROM minutes WHERE defense_id=? ORDER BY version_no", c.defense());
        System.out.println("OBS D09 versions=" + versions);
    }

    @Test @Order(10)
    void changementLieuEntretien() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long app = apply(s, pfeOffer(m, 1));
        applications.review(m, app);
        Instant slot = clock.instant().plus(Duration.ofDays(2));
        applications.scheduleInterview(m, app, slot, "Salle Rouge", null);
        applications.scheduleInterview(m, app, slot, "Salle Verte", null);
        String location = applicationQueries.mine(s).getFirst().interviewLocation();
        System.out.printf("OBS D10 interview=%s messagesRed=%d messagesGreen=%d%n", location,
                count("SELECT COUNT(*) FROM notification WHERE recipient_id=? AND body LIKE '%Salle Rouge%'", s.id()),
                count("SELECT COUNT(*) FROM notification WHERE recipient_id=? AND body LIKE '%Salle Verte%'", s.id()));
    }

    @Test @Order(11)
    void annulationAvantSignature() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long one = acceptedApplication(m, s, pfeOffer(m, 1));
        long a = applications.confirm(s, one).agreementId();
        agreements.cancel(coordinator, a, "Annulation fictive avant démarrage");
        long two = acceptedApplication(m, s, pfeOffer(m, 1));
        String outcome = "OK";
        try { applications.confirm(s, two); }
        catch (BusinessException e) { outcome = e.code(); }
        var first = applicationQueries.mine(s).stream().filter(r -> r.id() == one).findFirst().orElseThrow();
        System.out.printf("OBS D11 agreement=%s application=%s replacement=%s%n", first.agreementStatus(), first.status(), outcome);
    }

    @Test @Order(12)
    void stabiliteDesEffectifsArchives() {
        // À faire en dernier. Cette base de test vide au départ ne sert à aucun autre profil.
        Actor s = student("IID", 2);
        long old = jdbc.queryForObject("SELECT id FROM academic_year WHERE is_current=1", Long.class);
        yearAdmin.openNextYear(coordinator);
        yearAdmin.archive(coordinator, old);
        long before = reporting.coordinator(coordinator, old, programId("IID")).placement().getFirst().students();
        String outcome = "OK";
        try { accounts.delete(coordinator, s.id()); }
        catch (BusinessException e) { outcome = e.code(); }
        long after = reporting.coordinator(coordinator, old, programId("IID")).placement().getFirst().students();
        System.out.printf("OBS D12 removal=%s archivedEnrollmentBefore=%d after=%d%n", outcome, before, after);
    }
}
