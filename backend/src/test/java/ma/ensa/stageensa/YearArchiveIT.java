package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import ma.ensa.stageensa.agreements.AgreementQueries;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.reporting.YearAdminService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** RG48 : ouverture de l'année suivante, archivage, lecture seule y compris pour les tâches planifiées. */
class YearArchiveIT extends IntegrationTest {

    @Autowired YearAdminService yearAdmin;
    @Autowired AgreementQueries agreementQueries;
    @Autowired ReportingQueries reporting;
    @Autowired InternshipService internships;
    @Autowired ParameterService parameters;

    @Test
    void anneeArchiveeEnLectureSeule() {
        Actor manager = company("Khouribga", "Mines");
        Actor tutor = tutor(manager);
        Actor teacher = teacher();
        Actor student = student("IID", 5);
        Actor junior = student("IID", 2);
        long offer = pfeOffer(manager, 2);
        long g = signedAgreement(manager, tutor, student, teacher, offer);
        long old = jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, g);

        assertThatThrownBy(() -> yearAdmin.archive(coordinator, old)).hasFieldOrPropertyWithValue("code", "YEAR_IS_CURRENT");
        long next = yearAdmin.openNextYear(coordinator);
        assertThat(jdbc.queryForObject("SELECT label FROM academic_year WHERE id = ?", String.class, next)).isEqualTo("2027-2028");
        assertThat(count("SELECT level FROM enrollment WHERE student_id = ? AND year_id = ?", junior.id(), next)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM enrollment WHERE student_id = ? AND year_id = ?", student.id(), next))
                .as("diplômé non reconduit").isZero();
        assertThat(parameters.list(next)).hasSize(parameters.list(old).size());

        yearAdmin.archive(coordinator, old);
        // Mutations refusées sur l'année archivée.
        setToday(LocalDate.of(2027, 2, 20));
        assertThatThrownBy(() -> internships.uploadReport(student, g, "Rapport", pdfFile("file", "R")))
                .hasFieldOrPropertyWithValue("code", "YEAR_ARCHIVED");
        assertThatThrownBy(() -> agreements.cancel(coordinator, g, "x")).hasFieldOrPropertyWithValue("code", "YEAR_ARCHIVED");
        assertThatThrownBy(() -> parameters.update(coordinator, old, java.util.Map.of("report.intervalDays", 20)))
                .hasFieldOrPropertyWithValue("code", "YEAR_ARCHIVED");
        // Lectures conservées.
        var detail = agreementQueries.detail(student, g);
        assertThat(detail.summary().yearArchived()).isTrue();
        var dash = reporting.coordinator(coordinator, old, null);
        assertThat(dash.archived()).isTrue();
        assertThat(reporting.export(coordinator, "agreements", old, null).content().length).isGreaterThan(10);
        // Les tâches ignorent l'année archivée (relances, alertes, clôtures, expirations).
        setToday(LocalDate.of(2027, 3, 30));
        internships.lateReportReminders();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", "report-late:" + g + ":%")).isZero();
        assertThat(offers.closeExpired()).isZero();
        assertThat(applications.expireOverdue()).isZero();
        assertThatThrownBy(() -> yearAdmin.archive(coordinator, old)).hasFieldOrPropertyWithValue("code", "YEAR_ARCHIVED");
    }
}
