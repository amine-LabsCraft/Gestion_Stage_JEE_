package ma.ensa.stageensa.agreements;

import java.util.EnumSet;
import java.util.Set;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Rôles contextuels d'un compte sur un dossier de stage (RG6) : étudiant titulaire, responsable de
 * l'entreprise, tuteur désigné, encadrant courant, membre du jury ou coordinateur de la filière.
 */
@Component
public class AgreementAccess {

    public enum Relation { STUDENT, MANAGER, TUTOR, SUPERVISOR, JURY, COORDINATOR }

    private final JdbcTemplate jdbc;

    public AgreementAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Set<Relation> relations(Actor actor, long agreementId) {
        Set<Relation> result = EnumSet.noneOf(Relation.class);
        if (actor.isSystem()) {
            return result;
        }
        switch (actor.role()) {
            case ETUDIANT -> {
                if (count("SELECT COUNT(*) FROM agreement WHERE id = ? AND student_id = ?", agreementId, actor.id()) > 0) {
                    result.add(Relation.STUDENT);
                }
            }
            case ENTREPRISE -> {
                jdbc.query("""
                        SELECT m.is_manager, (g.tutor_account_id = m.account_id) AS tutor FROM agreement g
                        JOIN company_member m ON m.company_id = g.company_id AND m.account_id = ? WHERE g.id = ?""",
                        rs -> {
                            if (rs.getBoolean(1)) {
                                result.add(Relation.MANAGER);
                            }
                            if (rs.getBoolean(2)) {
                                result.add(Relation.TUTOR);
                            }
                        }, actor.id(), agreementId);
            }
            case ENSEIGNANT -> {
                if (count("SELECT COUNT(*) FROM supervision WHERE agreement_id = ? AND teacher_id = ? AND ended_at IS NULL",
                        agreementId, actor.id()) > 0) {
                    result.add(Relation.SUPERVISOR);
                }
                if (count("""
                        SELECT COUNT(*) FROM defense d JOIN jury_member j ON j.defense_id = d.id
                        WHERE d.agreement_id = ? AND j.teacher_id = ?""", agreementId, actor.id()) > 0) {
                    result.add(Relation.JURY);
                }
            }
            case COORDINATEUR -> {
                if (count("""
                        SELECT COUNT(*) FROM agreement g JOIN coordinator_program cp ON cp.program_id = g.program_id
                        WHERE g.id = ? AND cp.account_id = ?""", agreementId, actor.id()) > 0) {
                    result.add(Relation.COORDINATOR);
                }
            }
        }
        return result;
    }

    /** Exige au moins une des relations ; un dossier hors périmètre est introuvable (404). */
    public Set<Relation> require(Actor actor, long agreementId, Relation... allowed) {
        Set<Relation> rel = relations(actor, agreementId);
        if (rel.isEmpty()) {
            throw BusinessException.notFound("Dossier de stage");
        }
        for (Relation r : allowed) {
            if (rel.contains(r)) {
                return rel;
            }
        }
        throw BusinessException.forbidden("Cette action n'est pas ouverte à votre rôle sur ce dossier.");
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
