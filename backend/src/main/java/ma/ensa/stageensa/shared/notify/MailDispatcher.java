package ma.ensa.stageensa.shared.notify;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.config.AppProperties;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envoi de la file de courriels par petits lots, hors transaction métier et sans verrou pendant l'appel SMTP.
 * Réessais bornés avec délai croissant ; l'état ECHEC reste observable dans mail_outbox.
 */
@Service
public class MailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);

    private final JdbcTemplate jdbc;
    private final JavaMailSender sender;
    private final SchoolTime time;
    private final AppProperties properties;

    public MailDispatcher(JdbcTemplate jdbc, JavaMailSender sender, SchoolTime time, AppProperties properties) {
        this.jdbc = jdbc;
        this.sender = sender;
        this.time = time;
        this.properties = properties;
    }

    record Pending(long id, String to, String subject, String body, int attempts) {
    }

    public record DispatchResult(int sent, int failed) {
    }

    public DispatchResult dispatchDue() {
        Instant now = time.now();
        List<Pending> due = jdbc.query("""
                SELECT id, recipient_email, subject, body, attempts FROM mail_outbox
                WHERE status = 'EN_ATTENTE' AND next_attempt_at <= ? ORDER BY next_attempt_at, id LIMIT ?""",
                (rs, i) -> new Pending(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5)),
                Sql.utc(now), properties.mail().batchSize());
        int sent = 0;
        int failed = 0;
        for (Pending p : due) {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(properties.mail().from());
                message.setTo(p.to());
                message.setSubject(p.subject());
                message.setText(p.body() + "\n\nOuvrir StageENSA : " + properties.mail().appUrl()
                        + "\n\nMessage automatique de la plateforme StageENSA.");
                sender.send(message);
                jdbc.update("UPDATE mail_outbox SET status = 'ENVOYE', attempts = attempts + 1, sent_at = ?, "
                        + "last_error = NULL WHERE id = ? AND status = 'EN_ATTENTE'", Sql.utc(time.now()), p.id());
                sent++;
            } catch (MailException ex) {
                int attempts = p.attempts() + 1;
                boolean giveUp = attempts >= properties.mail().maxAttempts();
                Instant next = time.now().plus(Duration.ofSeconds(30L * (1L << Math.min(attempts, 8))));
                String error = ex.getClass().getSimpleName();
                jdbc.update("UPDATE mail_outbox SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ? "
                                + "WHERE id = ? AND status = 'EN_ATTENTE'",
                        giveUp ? "ECHEC" : "EN_ATTENTE", attempts, Sql.utc(next), error, p.id());
                log.warn("Échec d'envoi du courriel {} (tentative {}) : {}", p.id(), attempts, error);
                failed++;
            }
        }
        return new DispatchResult(sent, failed);
    }
}
