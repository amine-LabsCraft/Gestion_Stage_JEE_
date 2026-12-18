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
 * Envoi de la file de courriels par petits lots, hors transaction métier et sans verrou pendant l'appel SMTP (RG44).
 *
 * <p>D01 : chaque ligne est d'abord réservée par une mise à jour atomique qui incrémente {@code attempts} et repousse
 * {@code next_attempt_at} d'un bail. Le nombre de tentatives sert de jeton : seule l'instance qui a obtenu la réservation
 * (une ligne modifiée) envoie, puis finalise à condition que le jeton n'ait pas changé. Si le processus s'arrête avant
 * l'envoi, la ligne redevient éligible à l'expiration du bail. Réessais bornés avec délai croissant ; l'état ECHEC reste
 * observable dans mail_outbox.</p>
 *
 * <p>Fenêtre d'incertitude documentée : si le serveur SMTP accepte le message et que le processus s'arrête avant
 * l'accusé en base, le message est renvoyé après le bail (livraison « au moins une fois »).</p>
 */
@Service
public class MailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);

    /** Durée pendant laquelle une ligne réservée n'est pas reprise par une autre instance. */
    static final Duration LEASE = Duration.ofMinutes(5);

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

    record Pending(long id, String to, String subject, String body, int attempts, Long tokenId) {
    }

    public record DispatchResult(int sent, int failed) {
    }

    public DispatchResult dispatchDue() {
        Instant now = time.now();
        jdbc.update("""
                UPDATE mail_outbox m JOIN account_token t ON t.id = m.account_token_id
                SET m.body = '[contenu sensible effacé]', m.status = 'ECHEC', m.last_error = 'Lien périmé'
                WHERE m.`sensitive` = 1 AND m.status <> 'ENVOYE' AND m.body <> '[contenu sensible effacé]'
                AND (t.expires_at <= ? OR t.used_at IS NOT NULL)""", Sql.utc(now));
        List<Pending> due = jdbc.query("""
                SELECT id, recipient_email, subject, body, attempts, account_token_id FROM mail_outbox
                WHERE status = 'EN_ATTENTE' AND next_attempt_at <= ? ORDER BY next_attempt_at, id LIMIT ?""",
                (rs, i) -> new Pending(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5),
                        Sql.longOrNull(rs, "account_token_id")),
                Sql.utc(now), properties.mail().batchSize());
        int max = properties.mail().maxAttempts();
        int sent = 0;
        int failed = 0;
        for (Pending p : due) {
            if (p.attempts() >= max) {
                // Réservation expirée après la dernière tentative autorisée (arrêt du processus) : échec définitif.
                if (jdbc.update("UPDATE mail_outbox SET status = 'ECHEC', last_error = 'Réservation expirée' "
                        + "WHERE id = ? AND status = 'EN_ATTENTE' AND attempts = ?", p.id(), p.attempts()) == 1) {
                    failed++;
                }
                continue;
            }
            int token = p.attempts() + 1;
            int claimed = jdbc.update("""
                    UPDATE mail_outbox SET attempts = ?, next_attempt_at = ?
                    WHERE id = ? AND status = 'EN_ATTENTE' AND attempts = ? AND next_attempt_at <= ?""",
                    token, Sql.utc(time.now().plus(LEASE)), p.id(), p.attempts(), Sql.utc(now));
            if (claimed != 1) {
                continue; // une autre instance détient cette ligne
            }
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(properties.mail().from());
                message.setTo(p.to());
                message.setSubject(p.subject());
                String body = content(p);
                message.setText(body + "\n\nOuvrir StageENSA : " + properties.mail().appUrl()
                        + "\n\nMessage automatique de la plateforme StageENSA.");
                sender.send(message);
                if (jdbc.update("UPDATE mail_outbox SET status = 'ENVOYE', sent_at = ?, last_error = NULL, "
                        + "body = IF(`sensitive`, '[contenu sensible effacé]', body) "
                        + "WHERE id = ? AND status = 'EN_ATTENTE' AND attempts = ?", Sql.utc(time.now()), p.id(), token) == 1) {
                    sent++;
                } else {
                    log.warn("Courriel {} envoyé après expiration de sa réservation : accusé ignoré", p.id());
                }
            } catch (MailException ex) {
                boolean giveUp = token >= max;
                Instant next = time.now().plus(Duration.ofSeconds(30L * (1L << Math.min(token, 8))));
                String error = ex.getClass().getSimpleName();
                if (jdbc.update("UPDATE mail_outbox SET status = ?, next_attempt_at = ?, last_error = ? "
                                + "WHERE id = ? AND status = 'EN_ATTENTE' AND attempts = ?",
                        giveUp ? "ECHEC" : "EN_ATTENTE", Sql.utc(next), error, p.id(), token) == 1) {
                    failed++;
                }
                log.warn("Échec d'envoi du courriel {} (tentative {}) : {}", p.id(), token, error);
            }
        }
        return new DispatchResult(sent, failed);
    }

    private String content(Pending p) {
        if (p.tokenId() == null) {
            return p.body();
        }
        try {
            return SensitiveMail.open(properties.mail().key(), p.to(), p.tokenId(), p.body());
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new org.springframework.mail.MailPreparationException("Courriel protégé illisible.");
        }
    }
}
