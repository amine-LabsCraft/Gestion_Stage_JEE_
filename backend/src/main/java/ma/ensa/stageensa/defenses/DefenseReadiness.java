package ma.ensa.stageensa.defenses;

import java.util.ArrayList;
import java.util.List;

/**
 * État de préparation d'une soutenance de PFE signé. La même définition alimente la liste du coordinateur et le
 * contrôle de {@link DefenseService#schedule} : encadrant affecté et jury constitué (RG39), rapport final déposé (RG38).
 */
public final class DefenseReadiness {

    /** Soutenance planifiée (ou PV validé), dossier prêt à planifier, ou prérequis manquant. */
    public enum State { PLANIFIEE, PRETE, PREREQUIS_MANQUANT }

    /** Prérequis, dans l'ordre où le coordinateur les traite. */
    public enum Missing { ENCADRANT, JURY, RAPPORT_FINAL }

    public record Result(State state, List<Missing> missing) {
    }

    private DefenseReadiness() {
    }

    /** Prérequis absents pour programmer un créneau. */
    public static List<Missing> missing(boolean juryConstituted, boolean supervisorAssigned, boolean finalReport) {
        List<Missing> out = new ArrayList<>(3);
        if (!supervisorAssigned) {
            out.add(Missing.ENCADRANT);
        }
        if (!juryConstituted) {
            out.add(Missing.JURY);
        }
        if (!finalReport) {
            out.add(Missing.RAPPORT_FINAL);
        }
        return List.copyOf(out);
    }

    /** @param defenseStatus {@code null} sans jury, sinon JURY_CONSTITUE, PLANIFIEE ou PV_VALIDE. */
    public static Result of(String defenseStatus, boolean supervisorAssigned, boolean finalReport) {
        if ("PLANIFIEE".equals(defenseStatus) || "PV_VALIDE".equals(defenseStatus)) {
            return new Result(State.PLANIFIEE, List.of());
        }
        List<Missing> missing = missing(defenseStatus != null, supervisorAssigned, finalReport);
        return new Result(missing.isEmpty() ? State.PRETE : State.PREREQUIS_MANQUANT, missing);
    }
}
