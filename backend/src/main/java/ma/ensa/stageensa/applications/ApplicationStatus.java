package ma.ensa.stageensa.applications;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Cycle de vie de la candidature (RG18, RG22, D5 candidature). */
public enum ApplicationStatus {
    SOUMISE, EN_EXAMEN, ENTRETIEN, ACCEPTEE, REFUSEE, RETIREE, CONFIRMEE, ANNULEE, EXPIREE;

    /** Statuts comptés dans le plafond de candidatures actives (RG17). */
    public static final Set<ApplicationStatus> ACTIVE = EnumSet.of(SOUMISE, EN_EXAMEN, ENTRETIEN);

    /** Même définition pour les requêtes SQL (tableau de bord, export) : {@code 'SOUMISE','EN_EXAMEN','ENTRETIEN'}. */
    public static final String ACTIVE_SQL = ACTIVE.stream().map(s -> "'" + s.name() + "'").collect(Collectors.joining(","));

    /** Transitions autorisées ; toute autre est interdite (RG18). */
    public boolean canMoveTo(ApplicationStatus next) {
        return switch (this) {
            case SOUMISE -> next == EN_EXAMEN || next == RETIREE;
            case EN_EXAMEN -> next == ENTRETIEN || next == RETIREE;
            case ENTRETIEN -> next == ENTRETIEN || next == ACCEPTEE || next == REFUSEE || next == RETIREE;
            case ACCEPTEE -> next == CONFIRMEE || next == ANNULEE || next == EXPIREE;
            default -> false;
        };
    }
}
