package ma.ensa.stageensa.shared.notify;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notification interne et courriel en file, écrits dans la transaction métier (RG44, F7.1).
 * La clé fonctionnelle (événement, destinataire) neutralise les reprises et relances de jobs.
 */
@Service
public class NotificationService {

    private final JdbcTemplate jdbc;
    private final SchoolTime time;

    public NotificationService(JdbcTemplate jdbc, SchoolTime time) {
        this.jdbc = jdbc;
        this.time = time;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean notify(long recipientId, String eventKey, String title, String body, String link) {
        Instant now = time.now();
        int inserted = jdbc.update("""
                INSERT IGNORE INTO notification (recipient_id, event_key, title, body, link, created_at)
                VALUES (?, ?, ?, ?, ?, ?)""", recipientId, eventKey, title, body, link, Sql.utc(now));
        if (inserted == 0) {
            return false;
        }
        Long notificationId = jdbc.queryForObject(
                "SELECT id FROM notification WHERE event_key = ? AND recipient_id = ?", Long.class, eventKey,
                recipientId);
        jdbc.update("""
                INSERT INTO mail_outbox (notification_id, recipient_email, subject, body, status, attempts,
                                         next_attempt_at, created_at)
                SELECT ?, a.email, ?, ?, 'EN_ATTENTE', 0, ?, ? FROM account a WHERE a.id = ?""",
                notificationId, "[StageENSA] " + title, body, Sql.utc(now), Sql.utc(now), recipientId);
        return true;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyAll(Collection<Long> recipients, String eventKey, String title, String body, String link) {
        for (Long r : recipients) {
            notify(r, eventKey, title, body, link);
        }
    }

    /** Coordinateurs rattachés à une filière. */
    public List<Long> coordinatorsOf(long programId) {
        return jdbc.queryForList("""
                SELECT cp.account_id FROM coordinator_program cp JOIN account a ON a.id = cp.account_id
                WHERE cp.program_id = ? AND a.active = 1""", Long.class, programId);
    }

    public record NotificationView(long id, String title, String body, String link, Instant createdAt,
                                   Instant readAt) {
    }

    public List<NotificationView> list(long recipientId, boolean unreadOnly, int limit) {
        return jdbc.query("""
                SELECT id, title, body, link, created_at, read_at FROM notification
                WHERE recipient_id = ?""" + (unreadOnly ? " AND read_at IS NULL" : "")
                + " ORDER BY created_at DESC, id DESC LIMIT ?",
                (rs, i) -> new NotificationView(rs.getLong("id"), rs.getString("title"), rs.getString("body"),
                        rs.getString("link"), Sql.instant(rs, "created_at"), Sql.instant(rs, "read_at")),
                recipientId, limit);
    }

    public long unreadCount(long recipientId) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE recipient_id = ? AND read_at IS NULL",
                Long.class, recipientId);
        return n == null ? 0 : n;
    }

    /** Marque une notification lue ; une notification d'un autre destinataire est introuvable (404). */
    @Transactional
    public void markRead(long recipientId, long notificationId) {
        int updated = jdbc.update("""
                UPDATE notification SET read_at = COALESCE(read_at, ?) WHERE id = ? AND recipient_id = ?""",
                Sql.utc(time.now()), notificationId, recipientId);
        if (updated == 0) {
            throw BusinessException.notFound("Notification");
        }
    }

    @Transactional
    public void markAllRead(long recipientId) {
        jdbc.update("UPDATE notification SET read_at = ? WHERE recipient_id = ? AND read_at IS NULL",
                Sql.utc(time.now()), recipientId);
    }
}
