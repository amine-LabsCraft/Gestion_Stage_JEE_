package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.defenses.GradeCalculator;
import ma.ensa.stageensa.internships.InternshipService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * D09 (diagnostic du 12 décembre 2026) : rectification d'un PV après modification des paramètres (RG43, RG46).
 * Règle appliquée, documentée dans ARCHITECTURE.md (barème figé à l'engagement) : la version rectifiée reprend les
 * coefficients et seuils du PV initial. Les deux calculs possibles sont exposés ici ; la confirmation de l'encadrant
 * reste à obtenir. Classe isolée car elle modifie les paramètres de l'année.
 */
class MinutesRectificationIT extends IntegrationTest {

    @Autowired DefenseService defenses;
    @Autowired InternshipService internships;
    @Autowired ParameterService parameters;

    @Test
    void rectificationGardeLeBaremeDuPvInitial() {
        // Les deux calculs, moyenne du jury 19 et tuteur 10, seuils initiaux.
        var initial = new GradeCalculator.Thresholds(BigDecimal.TEN, BigDecimal.valueOf(12), BigDecimal.valueOf(14),
                BigDecimal.valueOf(16));
        List<BigDecimal> jury = List.of(BigDecimal.valueOf(20), BigDecimal.valueOf(20), BigDecimal.valueOf(17));
        assertThat(GradeCalculator.pfe(jury, BigDecimal.TEN, 60, 40, initial).finalRounded()).isEqualByComparingTo("15.40");
        assertThat(GradeCalculator.pfe(jury, BigDecimal.TEN, 50, 50, initial).finalRounded()).isEqualByComparingTo("14.50");

        Actor m = company("Rabat", "Conseil"), s = student("IID", 5), t = tutor(m);
        Actor sup = teacher(), president = teacher(), member = teacher();
        long a = signedAgreement(m, t, s, sup, pfeOffer(m, 1));
        setToday(LocalDate.of(2027, 5, 27));
        internships.uploadFinalReport(s, a, "Rapport final", pdfFile("file", "Rapport final"));
        long d = defenses.constituteJury(coordinator, a, List.of(sup.id(), president.id(), member.id()), president.id());
        var start = at(LocalDate.of(2027, 6, 15), 10, 0);
        defenses.schedule(coordinator, d, jdbc.queryForObject("SELECT id FROM room WHERE code = 'A101'", Long.class), start);
        clock.set(start.plusSeconds(3600));
        var scores = new LinkedHashMap<Long, BigDecimal>();
        jdbc.queryForList("SELECT id FROM criterion WHERE active = 1", Long.class).forEach(id -> scores.put(id, BigDecimal.TEN));
        internships.evaluate(t, a, scores, null);
        for (Actor j : List.of(sup, president, member)) {
            defenses.enterGrade(j, d, BigDecimal.valueOf(20));
        }
        defenses.validateMinutes(coordinator, d);
        Map<String, Object> v1 = jdbc.queryForMap("SELECT final_grade, mention, document_id FROM minutes WHERE defense_id = ? "
                + "AND version_no = 1", d);
        assertThat((BigDecimal) v1.get("final_grade")).isEqualByComparingTo("16.00");

        // Changement de pondération et de seuils après le PV initial.
        clock.advance(Duration.ofMinutes(5));
        long year = defenses.read(d, false).yearId();
        parameters.update(coordinator, year, Map.of("grade.juryWeight", 50, "grade.tutorWeight", 50,
                "grade.bien", 16, "grade.tresBien", 17));
        long amend = defenses.requestGradeAmendment(member, d, BigDecimal.valueOf(17), "Erreur de saisie fictive");
        defenses.decideGradeAmendment(coordinator, d, amend, true, null);

        Map<String, Object> v2 = jdbc.queryForMap("SELECT jury_weight, tutor_weight, final_grade, mention, admitted, "
                + "document_id, amendment_id FROM minutes WHERE defense_id = ? AND version_no = 2", d);
        assertThat(((BigDecimal) v2.get("jury_weight")).intValue()).isEqualTo(60);
        assertThat(((BigDecimal) v2.get("tutor_weight")).intValue()).isEqualTo(40);
        assertThat((BigDecimal) v2.get("final_grade")).isEqualByComparingTo("15.40");
        assertThat(v2.get("mention")).as("seuils initiaux (bien à 14), pas les nouveaux (bien à 16)").isEqualTo("BIEN");
        assertThat(((Number) v2.get("amendment_id")).longValue()).isEqualTo(amend);
        assertThat(v2.get("document_id")).isNotEqualTo(v1.get("document_id"));
        // Ancienne version, ancien PDF, motif et auteur conservés ; rien n'est recalculé en masse.
        assertThat(jdbc.queryForObject("SELECT final_grade FROM minutes WHERE defense_id = ? AND version_no = 1",
                BigDecimal.class, d)).isEqualByComparingTo("16.00");
        assertThat(count("SELECT COUNT(*) FROM document WHERE id = ?", ((Number) v1.get("document_id")).longValue())).isOne();
        assertThat(jdbc.queryForObject("SELECT reason FROM grade_amendment WHERE id = ?", String.class, amend))
                .isEqualTo("Erreur de saisie fictive");
        assertThat(count("SELECT COUNT(*) FROM grade_amendment WHERE id = ? AND requested_by = ?", amend, member.id())).isOne();
        assertThat(count("SELECT COUNT(*) FROM minutes WHERE defense_id = ?", d)).isEqualTo(2);
        // Le paramètre modifié s'applique aux nouveaux engagements de l'année.
        assertThat(parameters.rules(year).get(ma.ensa.stageensa.shared.params.RuleKey.JURY_WEIGHT)).isEqualTo(50);
    }
}
