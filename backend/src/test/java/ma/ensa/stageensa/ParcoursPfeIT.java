package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.defenses.DefenseQueries;
import ma.ensa.stageensa.defenses.DefenseReadiness;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.reporting.ReportingQueries;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Parcours vertical d'un PFE sur MySQL : offre, candidature, convention, suivi, évaluation, rapport final,
 * jury, planification, notes, PV (RG41, RG42) et rectification (RG43). Données fictives.
 */
class ParcoursPfeIT extends IntegrationTest {

    @Autowired InternshipService internships;
    @Autowired DefenseService defenses;
    @Autowired DefenseQueries defenseQueries;
    @Autowired DocumentService documents;
    @Autowired ReportingQueries reporting;

    private DefenseReadiness.Result readiness(long agreementId) {
        var row = defenseQueries.list(coordinator, null).stream().filter(r -> r.agreementId() == agreementId).findFirst()
                .orElseThrow();
        return new DefenseReadiness.Result(row.readiness(), row.missing());
    }

    @Test
    void parcoursCompletJusquAuPvRectifie() throws Exception {
        Actor manager = company("Casablanca", "Informatique");
        Actor tutor = tutor(manager);
        Actor supervisor = teacher();
        Actor president = teacher();
        Actor member = teacher();
        Actor student = student("IID", 5);
        long offerId = pfeOffer(manager, 1);
        long agreementId = signedAgreement(manager, tutor, student, supervisor, offerId);

        assertThat(jdbc.queryForObject("SELECT status FROM agreement WHERE id = ?", String.class, agreementId))
                .isEqualTo("SIGNEE");
        assertThat(jdbc.queryForObject("SELECT reference FROM agreement WHERE id = ?", String.class, agreementId))
                .isEqualTo("CONV-2026-0001");
        assertThat(jdbc.queryForObject("SELECT status FROM offer WHERE id = ?", String.class, offerId))
                .as("offre complète clôturée (RG13)").isEqualTo("CLOTUREE");

        // RG34 : pas de rapport avant le début du stage.
        assertThatThrownBy(() -> internships.uploadReport(student, agreementId, "R1", pdfFile("file", "R1")))
                .isInstanceOf(BusinessException.class).hasFieldOrPropertyWithValue("code", "REPORT_WINDOW_CLOSED");
        setToday(LocalDate.of(2027, 2, 20));
        long report = internships.uploadReport(student, agreementId, "Rapport de février", pdfFile("file", "R1"));
        internships.comment(supervisor, agreementId, report, "Bon début, préciser l'architecture.");
        internships.comment(tutor, agreementId, report, "Conforme aux attentes.");
        assertThat(jdbc.queryForList("SELECT author_role FROM report_comment WHERE report_id = ? ORDER BY id",
                String.class, report)).containsExactly("ENCADRANT", "TUTEUR");
        // Un étudiant ne commente pas (RG35).
        assertThatThrownBy(() -> internships.comment(student, agreementId, report, "x"))
                .isInstanceOf(BusinessException.class);

        // RG36 : évaluation après la fin seulement (fin = 2027-05-31).
        Map<Long, BigDecimal> scores = new LinkedHashMap<>();
        jdbc.queryForList("SELECT id FROM criterion WHERE active = 1 ORDER BY position", Long.class)
                .forEach(id -> scores.put(id, new BigDecimal("15")));
        setToday(LocalDate.of(2027, 5, 31));
        assertThatThrownBy(() -> internships.evaluate(tutor, agreementId, scores, null))
                .hasFieldOrPropertyWithValue("code", "EVALUATION_TOO_EARLY");
        setToday(LocalDate.of(2027, 6, 2));
        assertThat(internships.evaluate(tutor, agreementId, scores, "Stage réussi.")).isEqualByComparingTo("15.00");
        assertThatThrownBy(() -> internships.evaluate(tutor, agreementId, scores, null))
                .hasFieldOrPropertyWithValue("code", "EVALUATION_EXISTS");

        // État de préparation : même définition que le contrôle de planification.
        assertThat(readiness(agreementId)).isEqualTo(new DefenseReadiness.Result(DefenseReadiness.State.PREREQUIS_MANQUANT,
                List.of(DefenseReadiness.Missing.JURY, DefenseReadiness.Missing.RAPPORT_FINAL)));

        // F6.2, RG39 : jury de trois enseignants distincts incluant l'encadrant.
        assertThatThrownBy(() -> defenses.constituteJury(coordinator, agreementId,
                List.of(president.id(), member.id(), teacher().id()), president.id()))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        long defenseId = defenses.constituteJury(coordinator, agreementId,
                List.of(supervisor.id(), president.id(), member.id()), president.id());

        // RG38 : rapport final requis avant la programmation.
        var slot = at(LocalDate.of(2027, 6, 20), 10, 0);
        assertThatThrownBy(() -> defenses.schedule(coordinator, defenseId, roomId("A101"), slot))
                .hasFieldOrPropertyWithValue("code", "FINAL_REPORT_REQUIRED");
        assertThat(readiness(agreementId).missing()).containsExactly(DefenseReadiness.Missing.RAPPORT_FINAL);
        internships.uploadFinalReport(student, agreementId, "Rapport final", pdfFile("file", "Rapport final"));
        assertThat(readiness(agreementId)).isEqualTo(new DefenseReadiness.Result(DefenseReadiness.State.PRETE, List.of()));
        defenses.schedule(coordinator, defenseId, roomId("A101"), slot);
        assertThat(readiness(agreementId).state()).isEqualTo(DefenseReadiness.State.PLANIFIEE);
        assertThat(count("SELECT COUNT(*) FROM teacher_booking WHERE defense_id = ?", defenseId)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM notification WHERE event_key LIKE ?", "defense:" + defenseId + ":slot:%"))
                .as("étudiant et trois jurés notifiés (F6.4)").isEqualTo(4);

        // F6.5 : saisie à partir de l'heure de soutenance.
        assertThatThrownBy(() -> defenses.enterGrade(president, defenseId, new BigDecimal("14")))
                .hasFieldOrPropertyWithValue("code", "DEFENSE_NOT_HELD");
        clock.set(at(LocalDate.of(2027, 6, 20), 10, 50));
        defenses.enterGrade(president, defenseId, new BigDecimal("14"));
        defenses.enterGrade(supervisor, defenseId, new BigDecimal("16"));
        assertThatThrownBy(() -> defenses.validateMinutes(coordinator, defenseId))
                .hasFieldOrPropertyWithValue("code", "GRADES_MISSING");
        defenses.enterGrade(member, defenseId, new BigDecimal("18"));
        assertThatThrownBy(() -> defenses.enterGrade(student, defenseId, BigDecimal.TEN))
                .isInstanceOf(BusinessException.class);

        defenses.validateMinutes(coordinator, defenseId);
        Map<String, Object> m = jdbc.queryForMap("SELECT * FROM minutes WHERE defense_id = ? AND version_no = 1", defenseId);
        assertThat((BigDecimal) m.get("jury_average")).isEqualByComparingTo("16.00");
        assertThat((BigDecimal) m.get("final_grade")).isEqualByComparingTo("15.60");
        assertThat(m.get("mention")).isEqualTo("BIEN");
        byte[] pv = documents.content(((Number) m.get("document_id")).longValue());
        java.nio.file.Files.write(java.nio.file.Path.of("target", "pv-exemple.pdf"), pv);
        String text = new PDFTextStripper().getText(Loader.loadPDF(pv));
        assertThat(text).contains("15,60 / 20").contains("Bien").contains("Admis").contains("CONV-2026-0001")
                .contains("PROCÈS-VERBAL DE SOUTENANCE").contains("Notes du jury").contains("14,00 / 20")
                .contains("Fait à Khouribga").contains("Page 1 / ");

        // RG43 : notes verrouillées ; rectification motivée puis nouvelle version.
        assertThatThrownBy(() -> defenses.enterGrade(member, defenseId, new BigDecimal("17")))
                .hasFieldOrPropertyWithValue("code", "GRADES_LOCKED");
        assertThatThrownBy(() -> defenses.requestGradeAmendment(member, defenseId, new BigDecimal("17"), " "))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        long amendment = defenses.requestGradeAmendment(member, defenseId, new BigDecimal("17"), "Erreur de report.");
        defenses.decideGradeAmendment(coordinator, defenseId, amendment, true, "Vérifié sur la grille.");
        Map<String, Object> v2 = jdbc.queryForMap("SELECT * FROM minutes WHERE defense_id = ? AND version_no = 2", defenseId);
        assertThat((BigDecimal) v2.get("final_grade")).isEqualByComparingTo("15.40");
        assertThat(((Number) v2.get("amendment_id")).longValue()).isEqualTo(amendment);
        assertThat(count("SELECT COUNT(*) FROM minutes WHERE defense_id = ?", defenseId)).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM audit_event WHERE action = 'RECTIFICATION_APPROUVEE' AND reason IS NOT NULL"))
                .isEqualTo(1);

        // Lecture : l'étudiant voit le PV validé sans le détail des notes ; un enseignant extérieur ne voit rien.
        var forStudent = defenseQueries.detail(student, defenseId);
        assertThat(forStudent.minutes().finalGrade()).isEqualByComparingTo("15.40");
        assertThat(forStudent.minutes().grades()).isEmpty();
        Actor outsider = teacher();
        assertThatThrownBy(() -> defenseQueries.detail(outsider, defenseId)).hasFieldOrPropertyWithValue("code", "NOT_FOUND");

        var dashboard = reporting.student(student);
        assertThat(dashboard.agreementStatus()).isEqualTo("SIGNEE");
        assertThat(dashboard.mention()).isEqualTo("BIEN");
    }

    private long roomId(String code) {
        return jdbc.queryForObject("SELECT id FROM room WHERE code = ?", Long.class, code);
    }
}
