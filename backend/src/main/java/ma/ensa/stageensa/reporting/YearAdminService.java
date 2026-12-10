package ma.ensa.stageensa.reporting;

import java.time.LocalDate;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG48 : ouverture de l'année suivante puis archivage de l'année close. L'archivage prend le verrou exclusif
 * de l'année : il attend la fin des mutations en cours, puis toute mutation ultérieure reçoit YEAR_ARCHIVED.
 */
@Service
public class YearAdminService {

    private final JdbcTemplate jdbc;
    private final YearService years;
    private final ParameterService parameters;
    private final AuditService audit;
    private final SchoolTime time;

    public YearAdminService(JdbcTemplate jdbc, YearService years, ParameterService parameters, AuditService audit,
                            SchoolTime time) {
        this.jdbc = jdbc;
        this.years = years;
        this.parameters = parameters;
        this.audit = audit;
        this.time = time;
    }

    /** Crée l'année N+1, la rend courante, copie les paramètres et reconduit les inscriptions au niveau suivant. */
    @Transactional
    public long openNextYear(Actor actor) {
        actor.require(Role.COORDINATEUR);
        YearService.Year current = years.lockExclusive(years.current().id());
        if (!current.current()) {
            throw BusinessException.conflict("YEAR_CHANGED", "L'année courante a changé ; rechargez.");
        }
        int first = current.firstYear() + 1;
        String label = first + "-" + (first + 1);
        if (count("SELECT COUNT(*) FROM academic_year WHERE first_year = ?", first) > 0) {
            throw BusinessException.conflict("YEAR_EXISTS", "L'année " + label + " existe déjà.");
        }
        jdbc.update("UPDATE academic_year SET is_current = 0 WHERE id = ?", current.id());
        jdbc.update("""
                INSERT INTO academic_year (label, first_year, starts_on, ends_on, status, is_current)
                VALUES (?, ?, ?, ?, 'ACTIVE', 1)""", label, first, LocalDate.of(first, 9, 1), LocalDate.of(first + 1, 8, 31));
        long id = jdbc.queryForObject("SELECT id FROM academic_year WHERE first_year = ?", Long.class, first);
        parameters.copy(current.id(), id);
        int carried = jdbc.update("""
                INSERT INTO enrollment (student_id, year_id, program_id, level, final_year)
                SELECT e.student_id, ?, e.program_id, e.level + 1, (e.level + 1 = p.years_count)
                FROM enrollment e JOIN program p ON p.id = e.program_id JOIN account a ON a.id = e.student_id
                WHERE e.year_id = ? AND e.level < p.years_count AND a.active = 1""", id, current.id());
        audit.record(actor, "ANNEE_OUVERTE", "ANNEE", id, id, null, null,
                label + " ; " + carried + " inscriptions reconduites au niveau suivant");
        return id;
    }

    /** Archive une année qui n'est plus courante ; ses données deviennent consultables en lecture seule. */
    @Transactional
    public void archive(Actor actor, long yearId) {
        actor.require(Role.COORDINATEUR);
        YearService.Year year = years.lockExclusive(yearId);
        if (year.archived()) {
            throw BusinessException.conflict("YEAR_ARCHIVED", "L'année " + year.label() + " est déjà archivée.");
        }
        if (year.current()) {
            throw BusinessException.conflict("YEAR_IS_CURRENT",
                    "Ouvrez d'abord l'année suivante : l'année courante ne peut pas être archivée.");
        }
        jdbc.update("UPDATE academic_year SET status = 'ARCHIVED', archived_at = ? WHERE id = ?", Sql.utc(time.now()), yearId);
        audit.record(actor, "ANNEE_ARCHIVEE", "ANNEE", yearId, yearId, null, null, year.label());
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }
}
