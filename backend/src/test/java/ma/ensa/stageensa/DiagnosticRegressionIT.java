package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import ma.ensa.stageensa.agreements.AgreementService;
import ma.ensa.stageensa.applications.ApplicationQueries;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Régressions des diagnostics du 12 décembre 2026 (D03, D06, D07, D08, D10 et caractérisation de D11).
 * Les observations d'origine sont dans docs/validation/DIAGNOSTIC-BACKEND.md ; chaque test échouait
 * sur le code initial pour la raison décrite (sorties OBS de PassageDiagnosticIT).
 */
class DiagnosticRegressionIT extends IntegrationTest {

    @Autowired ApplicationQueries applicationQueries;
    @Autowired ReportingQueries reporting;
    @Autowired InternshipService internships;
    @Autowired DefenseService defenses;

    record Case(Actor student, Actor manager, Actor tutor, Actor supervisor, Actor president, Actor member,
                long agreement, long defense, Instant start) {}

    private long room(String code) {
        return jdbc.queryForObject("SELECT id FROM room WHERE code = ?", Long.class, code);
    }

    /** PFE signé (fin 31/05/2027), rapport final déposé, jury constitué ; planifié en A101 si {@code juneDay} > 0. */
    private Case juryCase(int juneDay) {
        clock.set(T0);
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5), t = tutor(m);
        Actor sup = teacher(), p = teacher(), juror = teacher();
        long a = signedAgreement(m, t, s, sup, pfeOffer(m, 1));
        setToday(LocalDate.of(2027, 5, 27));
        internships.uploadFinalReport(s, a, "Rapport final", pdfFile("file", "Rapport final"));
        long d = defenses.constituteJury(coordinator, a, List.of(sup.id(), p.id(), juror.id()), p.id());
        Instant start = juneDay > 0 ? at(LocalDate.of(2027, 6, juneDay), 10, 0) : null;
        if (start != null) {
            defenses.schedule(coordinator, d, room("A101"), start);
        }
        return new Case(s, m, t, sup, p, juror, a, d, start);
    }

    private void evaluate(Actor tutor, long agreement, int value) {
        var scores = new LinkedHashMap<Long, BigDecimal>();
        jdbc.queryForList("SELECT id FROM criterion WHERE active = 1", Long.class)
                .forEach(id -> scores.put(id, BigDecimal.valueOf(value)));
        internships.evaluate(tutor, agreement, scores, null);
    }

    private static String code(Runnable action) {
        try {
            action.run();
            return "OK";
        } catch (BusinessException e) {
            return e.code();
        }
    }

    // ------------------------------------------------------------------ D06

    @Test
    void d06ChangementDeSalleNotifieChaqueDestinataireAvecLaNouvelleSalle() {
        Case c = juryCase(10);
        String key = "defense:" + c.defense() + ":slot:%";
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", key)).isEqualTo(4);
        long audits = count("SELECT COUNT(*) FROM audit_event WHERE entity_type = 'SOUTENANCE' AND entity_id = ?", c.defense());

        // Rejeu exact : aucun effet (ni message, ni journal, ni réservation).
        defenses.schedule(coordinator, c.defense(), room("A101"), c.start());
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", key)).isEqualTo(4);
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_type = 'SOUTENANCE' AND entity_id = ?", c.defense()))
                .isEqualTo(audits);

        // A101 → A102 à heure fixe : quatre nouveaux messages qui citent A102.
        defenses.schedule(coordinator, c.defense(), room("A102"), c.start());
        assertThat(count("SELECT COUNT(*) FROM room_booking WHERE defense_id = ? AND room_id = ?", c.defense(), room("A102")))
                .isOne();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ? AND body LIKE '%A102%' "
                + "AND title = 'Soutenance modifiée'", key)).isEqualTo(4);
        for (Actor who : List.of(c.student(), c.supervisor(), c.president(), c.member())) {
            String last = jdbc.queryForObject("SELECT body FROM notification WHERE recipient_id = ? AND event_key LIKE ? "
                    + "ORDER BY id DESC LIMIT 1", String.class, who.id(), key);
            assertThat(last).contains("A102").doesNotContain("A101");
        }
        assertThat(jdbc.queryForObject("SELECT link FROM notification WHERE recipient_id = ? AND event_key LIKE ? "
                + "ORDER BY id DESC LIMIT 1", String.class, c.student().id(), key)).isEqualTo("/soutenances/" + c.defense());

        // Retour A102 → A101 : de nouveau quatre messages, cette fois avec A101.
        defenses.schedule(coordinator, c.defense(), room("A101"), c.start());
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", key)).isEqualTo(12);
        assertThat(jdbc.queryForObject("SELECT body FROM notification WHERE recipient_id = ? AND event_key LIKE ? "
                + "ORDER BY id DESC LIMIT 1", String.class, c.member().id(), key)).contains("A101");
        // Chaque message interne a son courriel en file (RG44).
        assertThat(count("SELECT COUNT(*) FROM mail_outbox o JOIN notification n ON n.id = o.notification_id "
                + "WHERE n.event_key LIKE ?", key)).isEqualTo(12);
    }

    @Test
    void d06ReplanificationsConcurrentesSansMessageContradictoire() throws Exception {
        Case c = juryCase(16);
        var go = new CountDownLatch(1);
        List<Callable<String>> moves = List.of(
                () -> { go.await(); return code(() -> defenses.schedule(coordinator, c.defense(), room("A102"), c.start())); },
                () -> { go.await(); return code(() -> defenses.schedule(coordinator, c.defense(), room("B201"), c.start())); });
        List<String> outcomes = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = moves.stream().map(pool::submit).toList();
            go.countDown();
            for (var f : futures) {
                outcomes.add(f.get(20, TimeUnit.SECONDS));
            }
        }
        assertThat(outcomes).containsOnly("OK");
        String finalRoom = jdbc.queryForObject("SELECT r.code FROM defense d JOIN room r ON r.id = d.room_id WHERE d.id = ?",
                String.class, c.defense());
        // Le dernier message reçu par chacun désigne la salle réellement réservée.
        for (Actor who : List.of(c.student(), c.supervisor(), c.president(), c.member())) {
            assertThat(jdbc.queryForObject("SELECT body FROM notification WHERE recipient_id = ? AND event_key LIKE ? "
                    + "ORDER BY id DESC LIMIT 1", String.class, who.id(), "defense:" + c.defense() + ":slot:%"))
                    .contains(finalRoom);
        }
        assertThat(count("SELECT COUNT(*) FROM room_booking WHERE defense_id = ?", c.defense())).isOne();
    }

    // ------------------------------------------------------------------ D10

    @Test
    void d10DeplacementEntretienAnnonceLeNouveauLieu() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long app = apply(s, pfeOffer(m, 1));
        applications.review(m, app);
        Instant slot = clock.instant().plus(Duration.ofDays(2));
        String key = "application:" + app + ":interview:%";
        applications.scheduleInterview(m, app, slot, "Salle Rouge", null);
        applications.scheduleInterview(m, app, slot, "Salle Rouge", null); // rejeu exact
        assertThat(count("SELECT COUNT(*) FROM notification WHERE recipient_id = ? AND event_key LIKE ?", s.id(), key)).isOne();

        applications.scheduleInterview(m, app, slot, "Salle Verte", null);
        assertThat(applicationQueries.mine(s).getFirst().interviewLocation()).isEqualTo("Salle Verte");
        assertThat(count("SELECT COUNT(*) FROM notification WHERE recipient_id = ? AND body LIKE '%Salle Verte%' "
                + "AND title = 'Entretien modifié'", s.id())).isOne();

        applications.scheduleInterview(m, app, slot, "Salle Rouge", null); // A → B → A
        applications.scheduleInterview(m, app, slot.plus(Duration.ofHours(2)), "Salle Rouge", null); // heure
        applications.scheduleInterview(m, app, slot.plus(Duration.ofHours(2)), null, "https://visio.example/salle"); // lien
        assertThat(count("SELECT COUNT(*) FROM notification WHERE recipient_id = ? AND event_key LIKE ?", s.id(), key))
                .isEqualTo(5);
        String last = jdbc.queryForObject("SELECT body FROM notification WHERE recipient_id = ? AND event_key LIKE ? "
                + "ORDER BY id DESC LIMIT 1", String.class, s.id(), key);
        assertThat(last).contains("https://visio.example/salle");
        assertThat(jdbc.queryForObject("SELECT link FROM notification WHERE recipient_id = ? AND event_key LIKE ? "
                + "ORDER BY id DESC LIMIT 1", String.class, s.id(), key)).isEqualTo("/etudiant/candidatures");
    }

    // ------------------------------------------------------------------ D07

    @Test
    void d07ReaffectationAvantJuryLibre() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5), t = tutor(m), sup = teacher(), other = teacher();
        long a = signedAgreement(m, t, s, sup, pfeOffer(m, 1));
        supervisions.assign(coordinator, a, other.id());
        assertThat(count("SELECT COUNT(*) FROM supervision WHERE agreement_id = ? AND teacher_id = ? AND ended_at IS NULL",
                a, other.id())).isOne();
    }

    @Test
    void d07ReaffectationApresJuryPreserveUnJuryValide() {
        Case c = juryCase(17);
        Actor replacement = teacher();
        long bookings = count("SELECT COUNT(*) FROM teacher_booking WHERE defense_id = ?", c.defense());

        // Le nouvel encadrant n'est pas juré : refus explicite, rien ne change.
        assertThat(code(() -> supervisions.assign(coordinator, c.agreement(), replacement.id())))
                .isEqualTo("JURY_SUPERVISOR_MISSING");
        assertThat(count("SELECT COUNT(*) FROM supervision WHERE agreement_id = ? AND teacher_id = ? AND ended_at IS NULL",
                c.agreement(), c.supervisor().id())).isOne();
        // Le président ne peut pas devenir encadrant.
        assertThat(code(() -> supervisions.assign(coordinator, c.agreement(), c.president().id())))
                .isEqualTo("JURY_SUPERVISOR_MISSING");

        // Procédure existante : recomposer le jury avec le futur encadrant comme membre, puis réaffecter.
        defenses.constituteJury(coordinator, c.agreement(), List.of(c.supervisor().id(), c.president().id(),
                replacement.id()), c.president().id());
        supervisions.assign(coordinator, c.agreement(), replacement.id());
        assertThat(jdbc.queryForObject("SELECT jury_role FROM jury_member WHERE defense_id = ? AND teacher_id = ?",
                String.class, c.defense(), replacement.id())).isEqualTo("ENCADRANT");
        assertThat(jdbc.queryForObject("SELECT jury_role FROM jury_member WHERE defense_id = ? AND teacher_id = ?",
                String.class, c.defense(), c.supervisor().id())).isEqualTo("MEMBRE");
        assertThat(count("SELECT COUNT(DISTINCT teacher_id) FROM jury_member WHERE defense_id = ?", c.defense())).isEqualTo(3);
        assertThat(count("""
                SELECT COUNT(*) FROM jury_member j JOIN supervision s ON s.teacher_id = j.teacher_id
                WHERE j.defense_id = ? AND s.agreement_id = ? AND s.ended_at IS NULL""", c.defense(), c.agreement())).isOne();
        assertThat(count("SELECT COUNT(*) FROM teacher_booking WHERE defense_id = ?", c.defense())).isEqualTo(bookings);
        assertThat(count("SELECT COUNT(*) FROM teacher_booking WHERE defense_id = ? AND teacher_id = ?",
                c.defense(), replacement.id())).isOne();
    }

    @Test
    void d07ReaffectationRefuseeApresNoteOuPv() {
        Case c = juryCase(18);
        Actor replacement = teacher();
        defenses.constituteJury(coordinator, c.agreement(), List.of(c.supervisor().id(), c.president().id(),
                replacement.id()), c.president().id());
        clock.set(c.start().plusSeconds(3600));
        defenses.enterGrade(c.president(), c.defense(), BigDecimal.valueOf(14));
        assertThat(code(() -> supervisions.assign(coordinator, c.agreement(), replacement.id()))).isEqualTo("GRADES_ENTERED");

        evaluate(c.tutor(), c.agreement(), 12);
        defenses.enterGrade(c.supervisor(), c.defense(), BigDecimal.valueOf(15));
        defenses.enterGrade(replacement, c.defense(), BigDecimal.valueOf(16));
        defenses.validateMinutes(coordinator, c.defense());
        String grades = jdbc.queryForList("SELECT CONCAT(teacher_id, '=', grade) FROM jury_grade WHERE defense_id = ? ORDER BY teacher_id",
                String.class, c.defense()).toString();
        assertThat(code(() -> supervisions.assign(coordinator, c.agreement(), replacement.id()))).isEqualTo("MINUTES_LOCKED");
        assertThat(jdbc.queryForList("SELECT CONCAT(teacher_id, '=', grade) FROM jury_grade WHERE defense_id = ? ORDER BY teacher_id",
                String.class, c.defense()).toString()).isEqualTo(grades);
        assertThat(count("SELECT COUNT(*) FROM supervision WHERE agreement_id = ? AND teacher_id = ? AND ended_at IS NULL",
                c.agreement(), c.supervisor().id())).isOne();
    }

    // ------------------------------------------------------------------ D08

    private long amendment(Case c, LocalDate newEnd) {
        return agreements.requestAmendment(c.manager(), c.agreement(),
                new AgreementService.AmendmentInput("Prolongation fictive", newEnd, null, null, null, null));
    }

    private LocalDate end(long agreement) {
        return jdbc.queryForObject("SELECT end_date FROM agreement WHERE id = ?", java.sql.Date.class, agreement).toLocalDate();
    }

    @Test
    void d08AvenantRevérifieLaSoutenanceALApprobation() {
        // Nouvelle fin le jour même puis le lendemain de la soutenance : refus sans écriture partielle.
        for (int offset : new int[] {0, 1}) {
            Case c = juryCase(21 + offset);
            LocalDate defenseDay = LocalDate.of(2027, 6, 21 + offset);
            long request = amendment(c, defenseDay.plusDays(offset));
            long audits = count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action LIKE 'AVENANT_%'", c.agreement());
            assertThatThrownBy(() -> agreements.decideAmendment(coordinator, c.agreement(), request, true, null))
                    .isInstanceOf(BusinessException.class)
                    .hasFieldOrPropertyWithValue("code", "DEFENSE_BEFORE_END")
                    .hasMessageContaining("Replanifiez");
            assertThat(end(c.agreement())).isEqualTo(LocalDate.of(2027, 5, 31));
            assertThat(jdbc.queryForObject("SELECT status FROM agreement_amendment WHERE id = ?", String.class, request))
                    .isEqualTo("DEMANDE");
            assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action LIKE 'AVENANT_%'", c.agreement()))
                    .isEqualTo(audits);
            assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key = ?", "amendment:" + request + ":decided")).isZero();
            // Replanifier après la nouvelle fin rend l'approbation possible.
            defenses.schedule(coordinator, c.defense(), room("A101"), at(defenseDay.plusDays(offset + 1), 14, 0));
            agreements.decideAmendment(coordinator, c.agreement(), request, true, null);
            assertThat(end(c.agreement())).isEqualTo(defenseDay.plusDays(offset));
        }
        // Nouvelle fin la veille de la soutenance : approbation directe.
        Case c = juryCase(25);
        long request = amendment(c, LocalDate.of(2027, 6, 24));
        agreements.decideAmendment(coordinator, c.agreement(), request, true, null);
        assertThat(end(c.agreement())).isEqualTo(LocalDate.of(2027, 6, 24));
    }

    @Test
    void d08AvenantRefuseSiEvaluationAnterieureEtDecisionsSimultanees() throws Exception {
        Case c = juryCase(28);
        setToday(LocalDate.of(2027, 6, 2));
        evaluate(c.tutor(), c.agreement(), 13);
        long late = amendment(c, LocalDate.of(2027, 6, 5));
        assertThat(code(() -> agreements.decideAmendment(coordinator, c.agreement(), late, true, null)))
                .isEqualTo("EVALUATION_BEFORE_END");
        agreements.decideAmendment(coordinator, c.agreement(), late, false, "Évaluation déjà saisie");

        Case d = juryCase(29);
        long request = amendment(d, LocalDate.of(2027, 6, 15));
        var go = new CountDownLatch(1);
        List<String> outcomes = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = List.of(
                    pool.submit(() -> { go.await(); return code(() -> agreements.decideAmendment(coordinator, d.agreement(), request, true, null)); }),
                    pool.submit(() -> { go.await(); return code(() -> agreements.decideAmendment(coordinator, d.agreement(), request, false, "Refus")); }));
            go.countDown();
            for (var f : futures) {
                outcomes.add(f.get(20, TimeUnit.SECONDS));
            }
        }
        assertThat(outcomes).containsExactlyInAnyOrder("OK", "INVALID_TRANSITION");
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action IN ('AVENANT_APPROUVE','AVENANT_REFUSE')",
                d.agreement())).isOne();
    }

    // ------------------------------------------------------------------ D03

    @Test
    void d03EcheanceUniqueAvantPendantApres() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long first = acceptedApplication(m, s, pfeOffer(m, 1));
        Instant deadline = jdbc.queryForObject("SELECT expires_at FROM application WHERE id = ?", java.sql.Timestamp.class, first)
                .toInstant();
        long firstOffer = jdbc.queryForObject("SELECT offer_id FROM application WHERE id = ?", Long.class, first);

        clock.set(deadline.minusSeconds(1));
        var row = applicationQueries.mine(s).getFirst();
        assertThat(row.status()).isEqualTo("ACCEPTEE");
        assertThat(row.canConfirm()).isTrue();
        assertThat(reporting.student(s).proposals()).hasSize(1);

        for (Instant instant : List.of(deadline, deadline.plusSeconds(1))) {
            clock.set(instant);
            row = applicationQueries.mine(s).getFirst();
            assertThat(row.status()).isEqualTo("EXPIREE");
            assertThat(row.canConfirm()).isFalse();
            assertThat(reporting.student(s).proposals()).isEmpty();
            assertThat(code(() -> applications.confirm(s, first))).isEqualTo("ACCEPTANCE_EXPIRED");
        }

        // Une autre offre confirmée avant le passage de la tâche : l'ancienne expire, elle n'est pas annulée.
        long second = acceptedApplication(m, s, pfeOffer(m, 1));
        var confirmation = applications.confirm(s, second);
        assertThat(confirmation.cancelledApplicationIds()).doesNotContain(first).isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, first)).isEqualTo("EXPIREE");
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action = 'CANDIDATURE_EXPIREE'", first)).isOne();
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action = 'CANDIDATURE_ANNULEE'", first)).isZero();
        assertThat(count("""
                SELECT COUNT(*) FROM application WHERE offer_id = ? AND (status = 'CONFIRMEE'
                OR (status = 'ACCEPTEE' AND expires_at > ?))""", firstOffer, java.sql.Timestamp.from(clock.instant())))
                .as("l'acceptation échue ne réserve plus de place").isZero();
        // Deux passages de la tâche : l'acceptation déjà expirée n'est plus touchée.
        applications.expireOverdue();
        assertThat(applications.expireOverdue()).isZero();
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action = 'CANDIDATURE_EXPIREE'", first)).isOne();
    }

    @Test
    void d03TacheExpireUneSeuleFoisPuisFiltreEntreprise() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long app = acceptedApplication(m, s, pfeOffer(m, 1));
        clock.advance(Duration.ofDays(7));
        assertThat(applicationQueries.forCompany(m, null, "EXPIREE")).extracting(r -> r.id()).contains(app);
        assertThat(applicationQueries.forCompany(m, null, "ACCEPTEE")).extracting(r -> r.id()).doesNotContain(app);
        assertThat(applications.expireOverdue()).isPositive();
        assertThat(jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, app)).isEqualTo("EXPIREE");
        assertThat(applications.expireOverdue()).isZero();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key = ? AND recipient_id = ?",
                "application:" + app + ":expired", s.id())).isOne();
    }

    // ------------------------------------------------------------------ D11

    /**
     * Caractérisation (décision ouverte) : la règle de remplacement après annulation d'une convention non signée
     * n'est pas arrêtée. Invariants certains : RG23 tient, l'historique est conservé, aucune place n'est rouverte,
     * et l'étudiant voit pourquoi la confirmation est indisponible.
     */
    @Test
    void d11AnnulationAvantSignatureBlocageExpliqueSansRouvrirDePlace() {
        Actor m = company("Rabat", "Conseil"), s = student("IID", 5);
        long firstOffer = pfeOffer(m, 1);
        long one = acceptedApplication(m, s, firstOffer);
        long a = applications.confirm(s, one).agreementId();
        agreements.cancel(coordinator, a, "Annulation fictive avant démarrage");
        long two = acceptedApplication(m, s, pfeOffer(m, 1));

        var row = applicationQueries.mine(s).stream().filter(r -> r.id() == two).findFirst().orElseThrow();
        assertThat(row.canConfirm()).isFalse();
        assertThat(row.confirmBlockedReason()).contains("convention annulée").contains("coordination");
        assertThat(code(() -> applications.confirm(s, two))).isEqualTo("TYPE_ALREADY_CONFIRMED");
        assertThat(jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, one)).isEqualTo("CONFIRMEE");
        assertThat(jdbc.queryForObject("SELECT status FROM agreement WHERE id = ?", String.class, a)).isEqualTo("ANNULEE");
        assertThat(jdbc.queryForObject("SELECT status FROM offer WHERE id = ?", String.class, firstOffer))
                .as("aucune place rouverte sans règle validée").isEqualTo("CLOTUREE");
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE entity_id = ? AND action = 'CONVENTION_ANNULEE'", a)).isOne();
        // Un autre type de stage reste confirmable la même année.
        long summer = publishedOffer(m, OfferType.STAGE_ETE, 1, LocalDate.of(2027, 7, 1), 2, LocalDate.of(2026, 12, 15), "IID");
        long three = acceptedApplication(m, s, summer);
        assertThat(applicationQueries.mine(s).stream().filter(r -> r.id() == three).findFirst().orElseThrow().canConfirm()).isTrue();
    }
}
