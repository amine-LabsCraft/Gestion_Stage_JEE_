package ma.ensa.stageensa.defenses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import ma.ensa.stageensa.defenses.GradeCalculator.Mention;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** RG41, RG42 : pondération, seuils et cas limites (décision sur la valeur calculée). */
class GradeCalculatorTest {

    private static final GradeCalculator.Thresholds T = new GradeCalculator.Thresholds(
            BigDecimal.valueOf(10), BigDecimal.valueOf(12), BigDecimal.valueOf(14), BigDecimal.valueOf(16));

    private static List<BigDecimal> g(String... v) {
        return java.util.Arrays.stream(v).map(BigDecimal::new).toList();
    }

    @Test
    void exempleDeDemonstration() {
        var r = GradeCalculator.pfe(g("14", "16", "18"), new BigDecimal("15"), 60, 40, T);
        assertThat(r.juryAverage()).isEqualByComparingTo("16.00");
        assertThat(r.finalRounded()).isEqualByComparingTo("15.60");
        assertThat(r.mention()).isEqualTo(Mention.BIEN);
        assertThat(r.admitted()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"9.99,AJOURNE", "10,PASSABLE", "11.99,PASSABLE", "12,ASSEZ_BIEN", "13.99,ASSEZ_BIEN", "14,BIEN",
            "15.99,BIEN", "16,TRES_BIEN", "20,TRES_BIEN", "0,AJOURNE"})
    void seuilsDesMentions(String grade, Mention expected) {
        assertThat(GradeCalculator.mention(new BigDecimal(grade), T)).isEqualTo(expected);
    }

    @Test
    void decisionSurLaValeurExacteEtNonArrondie() {
        // Jury 10, 10, 9.99 → moyenne 9.99666… ; tuteur 9.995 : note exacte 9.9960 < 10 alors que l'arrondi affiche 10.00.
        var r = GradeCalculator.pfe(g("10", "10", "9.99"), new BigDecimal("9.995"), 60, 40, T);
        assertThat(r.finalRounded()).isEqualByComparingTo("10.00");
        assertThat(r.admitted()).isFalse();
        assertThat(r.mention()).isEqualTo(Mention.AJOURNE);
    }

    @Test
    void bornesZeroEtVingt() {
        assertThat(GradeCalculator.pfe(g("0", "0", "0"), BigDecimal.ZERO, 60, 40, T).finalRounded()).isEqualByComparingTo("0");
        assertThat(GradeCalculator.pfe(g("20", "20", "20"), new BigDecimal("20"), 60, 40, T).finalRounded())
                .isEqualByComparingTo("20");
    }

    @Test
    void autresTypesEvaluesParLeTuteurSeul() {
        var r = GradeCalculator.tutorOnly(new BigDecimal("12.5"), T);
        assertThat(r.juryAverage()).isNull();
        assertThat(r.finalRounded()).isEqualByComparingTo("12.50");
        assertThat(r.mention()).isEqualTo(Mention.ASSEZ_BIEN);
    }

    @Test
    void ponderationsParametreesEtControlees() {
        assertThat(GradeCalculator.pfe(g("10", "10", "10"), new BigDecimal("20"), 50, 50, T).finalRounded())
                .isEqualByComparingTo("15");
        assertThatThrownBy(() -> GradeCalculator.pfe(g("10"), BigDecimal.TEN, 60, 60, T))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
