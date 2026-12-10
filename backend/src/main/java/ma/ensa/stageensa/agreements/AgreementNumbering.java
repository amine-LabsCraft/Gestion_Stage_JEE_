package ma.ensa.stageensa.agreements;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Référence unique CONV-ANNEE-NNNN (RG30). Le compteur est incrémenté sous verrou de ligne dans la transaction
 * de validation : un rollback libère le numéro, deux validations concurrentes obtiennent deux numéros distincts.
 */
@Component
public class AgreementNumbering {

    private final JdbcTemplate jdbc;

    public AgreementNumbering(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(int yearValue) {
        jdbc.update("""
                INSERT INTO agreement_number (year_value, sequence_value) VALUES (?, 1)
                ON DUPLICATE KEY UPDATE sequence_value = sequence_value + 1""", yearValue);
        Integer value = jdbc.queryForObject("SELECT sequence_value FROM agreement_number WHERE year_value = ?",
                Integer.class, yearValue);
        return format(yearValue, value);
    }

    public static String format(int yearValue, int sequence) {
        return String.format("CONV-%d-%04d", yearValue, sequence);
    }
}
