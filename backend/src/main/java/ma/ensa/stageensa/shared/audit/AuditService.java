package ma.ensa.stageensa.shared.audit;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Journal append-only : qui, quand, quoi et motif (RG45, F7.5). Écrit dans la transaction métier. */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;
    private final SchoolTime time;

    public AuditService(JdbcTemplate jdbc, SchoolTime time) {
        this.jdbc = jdbc;
        this.time = time;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Actor actor, String action, String entityType, Long entityId, Long yearId, Long programId,
                       String reason, String details) {
        jdbc.update("""
                INSERT INTO audit_event (occurred_at, actor_id, actor_label, action, entity_type, entity_id, year_id,
                                         program_id, reason, details)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                Timestamp.from(time.now()), actor.isSystem() ? null : actor.id(),
                actor.isSystem() ? "Système" : actor.name() + " (" + actor.role() + ")",
                action, entityType, entityId, yearId, programId, truncate(reason), truncate(details));
    }

    private static String truncate(String s) {
        return s == null ? null : (s.length() > 1000 ? s.substring(0, 1000) : s);
    }

    public record AuditView(long id, Instant occurredAt, String actor, String action, String entityType, Long entityId,
                            String program, String reason, String details) {
    }

    public record AuditPage(List<AuditView> items, int page, int size, long total) {
    }

    /** Journal filtré par année et filières autorisées ; les événements sans filière restent visibles. */
    public AuditPage search(long yearId, Set<Long> programIds, String action, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE (e.year_id = ? OR e.year_id IS NULL) AND (e.program_id IS NULL");
        List<Object> args = new ArrayList<>();
        args.add(yearId);
        if (!programIds.isEmpty()) {
            where.append(" OR e.program_id IN (").append(String.join(",", programIds.stream().map(x -> "?").toList()))
                    .append(")");
            args.addAll(programIds);
        }
        where.append(")");
        if (action != null && !action.isBlank()) {
            where.append(" AND e.action = ?");
            args.add(action);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_event e" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<AuditView> items = jdbc.query("""
                SELECT e.id, e.occurred_at, e.actor_label, e.action, e.entity_type, e.entity_id, p.code, e.reason, e.details
                FROM audit_event e LEFT JOIN program p ON p.id = e.program_id""" + where
                + " ORDER BY e.occurred_at DESC, e.id DESC LIMIT ? OFFSET ?",
                (rs, i) -> new AuditView(rs.getLong(1), rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getString(3), rs.getString(4), rs.getString(5), (Long) rs.getObject(6), rs.getString(7),
                        rs.getString(8), rs.getString(9)),
                pageArgs.toArray());
        return new AuditPage(items, page, size, total == null ? 0 : total);
    }

    public Instant now() {
        return time.now();
    }
}
