package ma.ensa.stageensa.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Annuaire local après DemoSeeder et l'amorçage. Aucune route HTTP. */
@Component
@Profile("demo")
@Order(2)
public class DemoAccountsExporter implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final String destination;

    public DemoAccountsExporter(JdbcTemplate jdbc, ObjectMapper mapper,
                                @Value("${STAGEENSA_DEMO_ACCOUNTS_FILE:}") String destination) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.destination = destination;
    }

    record Entry(String type, String nom, String adresse, String etat, String contexte) {
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (destination.isBlank()) {
            return;
        }
        String schema = jdbc.queryForObject("SELECT DATABASE()", String.class);
        if (schema == null || !schema.endsWith("_demo")) {
            throw new IllegalStateException("Export refusé hors d'une base _demo.");
        }
        publish(Path.of(destination), accounts());
    }

    // Lecture globale strictement réservée aux identités fictives de la démonstration.
    List<Entry> accounts() {
        return jdbc.query("""
                SELECT CASE WHEN a.role <> 'ENTREPRISE' THEN a.role
                            WHEN m.is_manager THEN 'RESPONSABLE' ELSE 'TUTEUR' END AS type,
                       a.full_name, a.email,
                       CASE WHEN NOT a.active THEN 'DESACTIVE'
                            WHEN a.password_changed_at IS NULL AND EXISTS (
                                SELECT 1 FROM account_token tok
                                WHERE tok.account_id = a.id AND tok.purpose = 'INVITATION')
                            THEN 'INVITATION'
                            WHEN a.credentials_version > 0 THEN 'PERSONNALISE'
                            ELSE 'ACTIF' END AS etat,
                       CASE a.role
                         WHEN 'COORDINATEUR' THEN (
                           SELECT GROUP_CONCAT(p.code ORDER BY p.code SEPARATOR ', ')
                           FROM coordinator_program cp JOIN program p ON p.id = cp.program_id
                           WHERE cp.account_id = a.id)
                         WHEN 'ENSEIGNANT' THEN t.department
                         WHEN 'ENTREPRISE' THEN CONCAT(c.name, CASE c.validation_status
                           WHEN 'EN_ATTENTE' THEN ' (en attente de validation)'
                           WHEN 'REFUSEE' THEN ' (validation refusée)' ELSE '' END)
                         WHEN 'ETUDIANT' THEN (
                           SELECT CONCAT(CONVERT(p.code USING utf8mb4), ' · niveau ', e.level)
                           FROM enrollment e JOIN academic_year y ON y.id = e.year_id
                           JOIN program p ON p.id = e.program_id
                           WHERE e.student_id = a.id ORDER BY y.is_current DESC, e.year_id DESC LIMIT 1)
                       END AS contexte
                FROM account a
                LEFT JOIN teacher t ON t.account_id = a.id
                LEFT JOIN company_member m ON m.account_id = a.id
                LEFT JOIN company c ON c.id = m.company_id
                WHERE SUBSTRING_INDEX(a.email_normalized, '@', -1) = 'stageensa.example'
                   OR SUBSTRING_INDEX(a.email_normalized, '@', -1) LIKE '%.stageensa.example'
                ORDER BY CASE WHEN c.validation_status IN ('EN_ATTENTE', 'REFUSEE') THEN 1 ELSE 0 END, a.id
                """, (rs, index) -> new Entry(rs.getString("type"), rs.getString("full_name"), rs.getString("email"),
                rs.getString("etat"), rs.getString("contexte") == null ? "Non renseigné" : rs.getString("contexte")));
    }

    void publish(Path destinationFile, List<Entry> rows) throws IOException {
        Path target = destinationFile.toAbsolutePath();
        Path directory = Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(directory, ".comptes-", ".tmp");
        try {
            mapper.writeValue(temp.toFile(), rows);
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
