package ma.ensa.stageensa.defenses;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;

/**
 * RG41, RG42 : note finale pondérée et mention. La décision (admission, mention) porte sur la valeur
 * calculée en précision étendue ; l'arrondi à deux décimales ne sert qu'à l'affichage et au stockage.
 */
public final class GradeCalculator {

    private static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public enum Mention { AJOURNE, PASSABLE, ASSEZ_BIEN, BIEN, TRES_BIEN }

    public record Thresholds(BigDecimal pass, BigDecimal assezBien, BigDecimal bien, BigDecimal tresBien) {
    }

    public record Result(BigDecimal juryAverage, BigDecimal tutorGrade, BigDecimal finalExact, BigDecimal finalRounded,
                         Mention mention, boolean admitted) {
    }

    private GradeCalculator() {
    }

    public static BigDecimal mean(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Aucune note");
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal v : values) {
            sum = sum.add(v);
        }
        return sum.divide(BigDecimal.valueOf(values.size()), MC);
    }

    /** PFE : moyenne du jury et note du tuteur pondérées (60/40 par défaut). */
    public static Result pfe(List<BigDecimal> juryGrades, BigDecimal tutorGrade, int juryWeight, int tutorWeight,
                             Thresholds t) {
        if (juryWeight + tutorWeight != 100) {
            throw new IllegalArgumentException("Les pondérations doivent totaliser 100");
        }
        BigDecimal jury = mean(juryGrades);
        BigDecimal exact = jury.multiply(BigDecimal.valueOf(juryWeight), MC)
                .add(tutorGrade.multiply(BigDecimal.valueOf(tutorWeight), MC), MC)
                .divide(HUNDRED, MC);
        return result(jury, tutorGrade, exact, t);
    }

    /** Autres types : la note est celle du tuteur (RG41). */
    public static Result tutorOnly(BigDecimal tutorGrade, Thresholds t) {
        return result(null, tutorGrade, tutorGrade, t);
    }

    public static Mention mention(BigDecimal grade, Thresholds t) {
        if (grade.compareTo(t.pass()) < 0) {
            return Mention.AJOURNE;
        }
        if (grade.compareTo(t.assezBien()) < 0) {
            return Mention.PASSABLE;
        }
        if (grade.compareTo(t.bien()) < 0) {
            return Mention.ASSEZ_BIEN;
        }
        if (grade.compareTo(t.tresBien()) < 0) {
            return Mention.BIEN;
        }
        return Mention.TRES_BIEN;
    }

    public static String label(Mention m) {
        return switch (m) {
            case AJOURNE -> "Ajourné";
            case PASSABLE -> "Passable";
            case ASSEZ_BIEN -> "Assez bien";
            case BIEN -> "Bien";
            case TRES_BIEN -> "Très bien";
        };
    }

    private static Result result(BigDecimal jury, BigDecimal tutor, BigDecimal exact, Thresholds t) {
        Mention m = mention(exact, t);
        return new Result(jury == null ? null : jury.setScale(2, RoundingMode.HALF_UP), tutor.setScale(2, RoundingMode.HALF_UP),
                exact, exact.setScale(2, RoundingMode.HALF_UP), m, m != Mention.AJOURNE);
    }
}
