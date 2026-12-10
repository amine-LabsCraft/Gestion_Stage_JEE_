package ma.ensa.stageensa.accounts;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Périmètres d'accès (RG6) : filières du coordinateur, organisation et fonction d'un compte entreprise. */
@Component
public class Scopes {

    private final JdbcTemplate jdbc;

    public Scopes(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Membership(long companyId, boolean manager, CompanyStatus status, String companyName) {
    }

    public Set<Long> coordinatorPrograms(long coordinatorId) {
        return new LinkedHashSet<>(jdbc.queryForList(
                "SELECT program_id FROM coordinator_program WHERE account_id = ? ORDER BY program_id", Long.class,
                coordinatorId));
    }

    /** Filières du coordinateur, ou refus si le compte n'en coordonne aucune. */
    public Set<Long> programsOf(Actor actor) {
        actor.require(Role.COORDINATEUR);
        return coordinatorPrograms(actor.id());
    }

    public void requireCoordinatorOf(Actor actor, long programId) {
        actor.require(Role.COORDINATEUR);
        if (!coordinatorPrograms(actor.id()).contains(programId)) {
            throw BusinessException.notFound("Dossier");
        }
    }

    public Optional<Membership> membership(long accountId) {
        List<Membership> found = jdbc.query("""
                SELECT m.company_id, m.is_manager, c.validation_status, c.name FROM company_member m
                JOIN company c ON c.id = m.company_id WHERE m.account_id = ?""",
                (rs, i) -> new Membership(rs.getLong(1), rs.getBoolean(2), CompanyStatus.valueOf(rs.getString(3)),
                        rs.getString(4)), accountId);
        return found.stream().findFirst();
    }

    public Membership requireMembership(Actor actor) {
        actor.require(Role.ENTREPRISE);
        return membership(actor.id()).orElseThrow(() -> BusinessException.forbidden("Compte entreprise sans organisation."));
    }

    public Membership requireManager(Actor actor) {
        Membership m = requireMembership(actor);
        if (!m.manager()) {
            throw BusinessException.forbidden("Action réservée au responsable de l'entreprise.");
        }
        return m;
    }
}
