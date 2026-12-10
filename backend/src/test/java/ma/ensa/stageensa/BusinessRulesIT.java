package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.offers.OfferDtos;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Règles métier des modules 1 à 7 vérifiées sur MySQL avec l'horloge de test. */
class BusinessRulesIT extends IntegrationTest {

    @Autowired ParameterService parameters;
    @Autowired InternshipService internships;
    @Autowired DefenseService defenses;
    @Autowired ReportingQueries reporting;

    private long currentYear() {
        return jdbc.queryForObject("SELECT id FROM academic_year WHERE is_current = 1", Long.class);
    }

    private OfferDtos.OfferInput input(OfferType type, int months, LocalDate start, LocalDate deadline, String program) {
        return new OfferDtos.OfferInput("Offre règle " + seq(), "Description fictive.", null, type, months, start, deadline,
                "Khouribga", "Site fictif", 1, List.of(programId(program)), List.of());
    }

    @Test
    void offresDureesDatesEtValidation() {
        // RG3 : une entreprise non validée ne soumet pas.
        long pendingManager = accounts.registerCompany(new AccountDtos.CompanyRegistration("Entreprise en attente", "BTP",
                "Settat", "Responsable", null, "attente" + seq() + "@entreprise.stageensa.example", PASSWORD));
        Actor pending = new Actor(pendingManager, Role.ENTREPRISE, "Responsable", "x");
        long draft = offers.create(pending, input(OfferType.STAGE_ETE, 2, LocalDate.of(2027, 7, 1), LocalDate.of(2027, 5, 1), "GI"));
        assertThatThrownBy(() -> offers.submit(pending, draft)).hasFieldOrPropertyWithValue("code", "COMPANY_NOT_VALIDATED");

        Actor manager = company("Settat", "BTP");
        // RG8 : durée hors bornes du type (PFE 4 à 6 mois).
        assertThatThrownBy(() -> offers.create(manager, input(OfferType.PFE, 3, LocalDate.of(2027, 2, 1),
                LocalDate.of(2026, 12, 1), "IID"))).hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        // RG10 : date limite après le début.
        assertThatThrownBy(() -> offers.create(manager, input(OfferType.PFE, 4, LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 2), "IID"))).hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");

        // RG7 : refus motivé obligatoire ; coordinateur d'une autre filière : introuvable.
        long ok = offers.create(manager, input(OfferType.PFE, 4, LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 1), "IID"));
        offers.submit(manager, ok);
        assertThatThrownBy(() -> offers.review(coordinator, ok, false, " ")).hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        assertThatThrownBy(() -> offers.review(coordinatorOf("GE"), ok, true, null)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");
        offers.review(coordinator, ok, false, "Missions trop vagues.");
        assertThat(jdbc.queryForObject("SELECT status FROM offer WHERE id = ?", String.class, ok)).isEqualTo("REFUSEE");
        assertThatThrownBy(() -> offers.submit(manager, ok)).hasFieldOrPropertyWithValue("code", "INVALID_TRANSITION");
        offers.update(manager, ok, input(OfferType.PFE, 4, LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 1), "IID"));
        assertThat(jdbc.queryForObject("SELECT status FROM offer WHERE id = ?", String.class, ok)).isEqualTo("BROUILLON");
        offers.submit(manager, ok);
        offers.review(coordinator, ok, true, null);
        assertThat(jdbc.queryForObject("SELECT status FROM offer WHERE id = ?", String.class, ok)).isEqualTo("PUBLIEE");
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE action = 'OFFRE_REFUSEE' AND reason = 'Missions trop vagues.'"))
                .isEqualTo(1);

        // RG13 : clôture automatique après la date limite.
        setToday(LocalDate.of(2026, 12, 2));
        assertThat(offers.closeExpired()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM offer WHERE id = ?", String.class, ok)).isEqualTo("CLOTUREE");
    }

    @Test
    void candidaturesEligibilitePlafondEtTransitions() {
        Actor manager = company("Meknès", "Agroalimentaire");
        long pfe = pfeOffer(manager, 2);
        Actor fourthYear = student("IID", 4);
        assertThatThrownBy(() -> apply(fourthYear, pfe)).hasFieldOrPropertyWithValue("code", "PFE_FINAL_YEAR_ONLY");
        Actor geStudent = student("GE", 5);
        assertThatThrownBy(() -> apply(geStudent, pfe)).hasFieldOrPropertyWithValue("code", "PROGRAM_MISMATCH");

        // RG17 : cinq candidatures actives au plus.
        Actor s = student("IID", 5);
        for (int i = 0; i < 5; i++) {
            apply(s, pfeOffer(manager, 1));
        }
        long sixth = pfeOffer(manager, 1);
        assertThatThrownBy(() -> apply(s, sixth)).hasFieldOrPropertyWithValue("code", "TOO_MANY_ACTIVE_APPLICATIONS");

        // RG18 : transitions ; doublon refusé.
        Actor t = student("IID", 5);
        long app = apply(t, pfe);
        assertThatThrownBy(() -> apply(t, pfe)).hasFieldOrPropertyWithValue("code", "ALREADY_APPLIED");
        assertThatThrownBy(() -> applications.accept(manager, app)).hasFieldOrPropertyWithValue("code", "INVALID_TRANSITION");
        applications.review(manager, app);
        applications.scheduleInterview(manager, app, clock.instant().plus(Duration.ofDays(2)), null, "https://visio.example/x");
        assertThatThrownBy(() -> applications.reject(manager, app, "")).hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        applications.accept(manager, app);
        assertThatThrownBy(() -> applications.withdraw(t, app)).hasFieldOrPropertyWithValue("code", "INVALID_TRANSITION");

        // RG22 : expiration après le délai de confirmation, place libérée.
        clock.advance(Duration.ofDays(8));
        assertThat(applications.expireOverdue()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM application WHERE id = ?", String.class, app)).isEqualTo("EXPIREE");
        assertThatThrownBy(() -> applications.confirm(t, app)).hasFieldOrPropertyWithValue("code", "INVALID_TRANSITION");
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key = ?", "application:" + app + ":expired"))
                .isGreaterThanOrEqualTo(2);
        assertThat(applications.expireOverdue()).as("tâche idempotente").isZero();
    }

    @Test
    void conventionsDelaisRefusAffectationEtAlertes() {
        Actor manager = company("Safi", "Chimie");
        Actor tutor = tutor(manager);
        Actor student = student("IID", 5);
        long offer = pfeOffer(manager, 3);
        long g = applications.confirm(student, acceptedApplication(manager, student, offer)).agreementId();
        assertThatThrownBy(() -> agreements.submit(manager, g)).hasFieldOrPropertyWithValue("code", "AGREEMENT_INCOMPLETE");
        agreements.complete(manager, g, tutor.id(), "Sujet", "Missions", true, new java.math.BigDecimal("3000"));
        agreements.submit(manager, g);
        agreements.decide(coordinator, g, false, "Missions à détailler.");
        assertThat(jdbc.queryForObject("SELECT status FROM agreement WHERE id = ?", String.class, g)).isEqualTo("REFUSEE");
        agreements.complete(manager, g, tutor.id(), "Sujet", "Missions détaillées", true, new java.math.BigDecimal("3000"));
        agreements.submit(manager, g);
        assertThat(count("SELECT submission_round FROM agreement WHERE id = ?", g)).isEqualTo(2);

        // RG28 : alerte à J-7 du début (2027-02-01), une seule fois.
        setToday(LocalDate.of(2027, 1, 24));
        agreements.signatureAlerts();
        String key = "agreement:" + g + ":signature-alert";
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key = ?", key)).isZero();
        setToday(LocalDate.of(2027, 1, 25));
        agreements.signatureAlerts();
        agreements.signatureAlerts();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key = ?", key)).as("une seule alerte").isEqualTo(1);

        // RG27 : validation impossible à partir de la date de début.
        setToday(LocalDate.of(2027, 2, 1));
        assertThatThrownBy(() -> agreements.decide(coordinator, g, true, null)).hasFieldOrPropertyWithValue("code", "AGREEMENT_TOO_LATE");
    }

    @Test
    void plafondEncadrementEtParametres() {
        long year = currentYear();
        // RG46 : contrôles de cohérence.
        assertThatThrownBy(() -> parameters.update(coordinator, year, Map.of("grade.juryWeight", 70)))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        assertThatThrownBy(() -> parameters.update(coordinator, year, Map.of("supervision.maxStudents", 0)))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        parameters.update(coordinator, year, Map.of("supervision.maxStudents", 1));
        assertThat(parameters.rules(year).get(ma.ensa.stageensa.shared.params.RuleKey.MAX_SUPERVISED)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM rule_parameter WHERE year_id = ? AND param_key = 'supervision.maxStudents'", year))
                .as("historique versionné").isEqualTo(2);

        Actor manager = company("Nador", "Pêche");
        Actor tutor = tutor(manager);
        Actor teacher = teacher();
        long offer = pfeOffer(manager, 5);
        Actor s1 = student("IID", 5);
        Actor s2 = student("IID", 5);
        signedAgreement(manager, tutor, s1, teacher, offer);
        long g2 = applications.confirm(s2, acceptedApplication(manager, s2, offer)).agreementId();
        agreements.complete(manager, g2, tutor.id(), "Sujet", "Missions", false, null);
        agreements.submit(manager, g2);
        agreements.decide(coordinator, g2, true, null);
        // RG31 : pas de signature sans encadrant.
        assertThatThrownBy(() -> agreements.sign(manager, g2, pdfFile("file", "Convention")))
                .hasFieldOrPropertyWithValue("code", "SUPERVISOR_REQUIRED");
        assertThatThrownBy(() -> supervisions.assign(coordinator, g2, teacher.id()))
                .hasFieldOrPropertyWithValue("code", "SUPERVISION_LIMIT");
        parameters.update(coordinator, year, Map.of("supervision.maxStudents", 8));
    }

    @Test
    void suiviRelancesEtTypesSansSoutenance() {
        Actor manager = company("Errachidia", "Énergie");
        Actor tutor = tutor(manager);
        Actor teacher = teacher();
        Actor student = student("GI", 4);
        long ete = publishedOffer(manager, OfferType.STAGE_ETE, 1, LocalDate.of(2027, 7, 1), 2, LocalDate.of(2027, 5, 1), "GI");
        long g = signedAgreement(manager, tutor, student, teacher, ete);
        // RG37 : pas de soutenance hors PFE.
        assertThatThrownBy(() -> defenses.constituteJury(coordinator, g, List.of(teacher.id(), teacher().id(), teacher().id()),
                teacher.id())).hasFieldOrPropertyWithValue("code", "DEFENSE_PFE_ONLY");
        // RG33 : relance après 15 jours sans rapport, une fois par échéance, étudiant et encadrant.
        setToday(LocalDate.of(2027, 7, 16));
        internships.lateReportReminders();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", "report-late:" + g + ":%")).isZero();
        setToday(LocalDate.of(2027, 7, 17));
        internships.lateReportReminders();
        internships.lateReportReminders();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", "report-late:" + g + ":%")).isEqualTo(2);
        internships.uploadReport(student, g, "Rapport de juillet", pdfFile("file", "Rapport"));
        assertThat(reporting.student(student).reportsCount()).isEqualTo(1);
    }

    @Test
    void tauxDePlacementParEtudiantsDistincts() {
        Actor manager = company("Béni Mellal", "Mines");
        Actor tutor = tutor(manager);
        Actor teacher = teacher();
        long offer = publishedOffer(manager, OfferType.PFE, 5, LocalDate.of(2027, 2, 1), 4, LocalDate.of(2026, 12, 15), "GPEE");
        Actor placed = student("GPEE", 5);
        student("GPEE", 5);
        student("GPEE", 4);
        signedAgreement(manager, tutor, placed, teacher, offer);
        var dash = reporting.coordinator(coordinator, null, programId("GPEE"));
        var gpee = dash.placement().get(0);
        assertThat(gpee.students()).isEqualTo(3);
        assertThat(gpee.placed()).isEqualTo(1);
        assertThat(gpee.rate()).isEqualByComparingTo("33.3");
        var empty = reporting.coordinator(coordinatorOf("RST"), null, null).placement().get(0);
        assertThat(empty.students()).isZero();
        assertThat(empty.rate()).as("dénominateur nul").isNull();
    }
}
