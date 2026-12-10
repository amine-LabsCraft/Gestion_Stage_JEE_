package ma.ensa.stageensa.shared.year;

import java.time.LocalDate;
import java.util.List;
import ma.ensa.stageensa.shared.error.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Protocole d'archivage (RG48) : toute mutation métier verrouille la ligne de l'année en partage
 * (FOR SHARE) et vérifie qu'elle est active ; l'archivage prend un verrou exclusif sur la même ligne.
 */
@Service
public class YearService {

    private final JdbcTemplate jdbc;

    public YearService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Year(long id, String label, int firstYear, LocalDate startsOn, LocalDate endsOn, String status,
                       boolean current) {
        public boolean archived() {
            return "ARCHIVED".equals(status);
        }
    }

    private static final String COLUMNS = "id, label, first_year, starts_on, ends_on, status, is_current";

    private Year map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Year(rs.getLong("id"), rs.getString("label"), rs.getInt("first_year"),
                rs.getObject("starts_on", LocalDate.class), rs.getObject("ends_on", LocalDate.class),
                rs.getString("status"), rs.getBoolean("is_current"));
    }

    public Year current() {
        List<Year> years = jdbc.query("SELECT " + COLUMNS + " FROM academic_year WHERE is_current = 1",
                (rs, i) -> map(rs));
        if (years.isEmpty()) {
            throw BusinessException.conflict("NO_CURRENT_YEAR", "Aucune année universitaire courante n'est ouverte.");
        }
        return years.get(0);
    }

    public Year get(long yearId) {
        List<Year> years = jdbc.query("SELECT " + COLUMNS + " FROM academic_year WHERE id = ?", (rs, i) -> map(rs),
                yearId);
        if (years.isEmpty()) {
            throw BusinessException.notFound("Année universitaire");
        }
        return years.get(0);
    }

    public List<Year> all() {
        return jdbc.query("SELECT " + COLUMNS + " FROM academic_year ORDER BY first_year DESC", (rs, i) -> map(rs));
    }

    /** Verrou partagé à prendre en tête de toute mutation métier rattachée à une année. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Year lockForMutation(long yearId) {
        List<Year> years = jdbc.query("SELECT " + COLUMNS + " FROM academic_year WHERE id = ? FOR SHARE",
                (rs, i) -> map(rs), yearId);
        if (years.isEmpty()) {
            throw BusinessException.notFound("Année universitaire");
        }
        Year year = years.get(0);
        if (year.archived()) {
            throw BusinessException.conflict("YEAR_ARCHIVED",
                    "L'année " + year.label() + " est archivée : ses données sont en lecture seule.");
        }
        return year;
    }

    /** Verrou exclusif utilisé par l'archivage. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Year lockExclusive(long yearId) {
        List<Year> years = jdbc.query("SELECT " + COLUMNS + " FROM academic_year WHERE id = ? FOR UPDATE",
                (rs, i) -> map(rs), yearId);
        if (years.isEmpty()) {
            throw BusinessException.notFound("Année universitaire");
        }
        return years.get(0);
    }
}
