package ma.ensa.stageensa.applications;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Lectures des candidatures : suivi étudiant (F3.2) et file de l'entreprise (F3.3), périmètre RG6. */
@Service
public class ApplicationQueries {

    private final JdbcTemplate jdbc;
    private final Scopes scopes;
    private final SchoolTime time;

    public ApplicationQueries(JdbcTemplate jdbc, Scopes scopes, SchoolTime time) {
        this.jdbc = jdbc;
        this.scopes = scopes;
        this.time = time;
    }

    public record ApplicationRow(long id, String status, Instant submittedAt, Instant updatedAt, Instant expiresAt,
                                 String rejectionReason, String message, long offerId, String offerTitle,
                                 String offerType, String city, LocalDate startDate, LocalDate endDate,
                                 String companyName, long studentId, String studentName, String studentEmail,
                                 String studentNumber, String programCode, int level, boolean finalYear,
                                 String skills, String links, long cvDocumentId, long letterDocumentId,
                                 Instant interviewAt, String interviewLocation, String interviewLink,
                                 Long agreementId, String agreementStatus, String yearLabel,
                                 boolean canConfirm, String confirmBlockedReason) {
    }

    private static final String SELECT = """
            SELECT a.id, a.status, a.submitted_at, a.updated_at, a.expires_at, a.rejection_reason, a.message,
                   o.id AS offer_id, o.title, o.type, o.city, o.start_date, o.end_date, c.name AS company_name,
                   acc.id AS student_id, acc.full_name, acc.email, s.student_number, p.code, e.level, e.final_year,
                   s.skills, s.links, a.cv_document_id, a.letter_document_id,
                   i.scheduled_at, i.location, i.video_link, g.id AS agreement_id, g.status AS agreement_status,
                   y.label AS year_label, y.status AS year_status, a.year_id, a.offer_type
            FROM application a
            JOIN offer o ON o.id = a.offer_id
            JOIN company c ON c.id = o.company_id
            JOIN account acc ON acc.id = a.student_id
            JOIN student s ON s.account_id = a.student_id
            JOIN enrollment e ON e.id = a.enrollment_id
            JOIN program p ON p.id = e.program_id
            JOIN academic_year y ON y.id = a.year_id
            LEFT JOIN interview i ON i.application_id = a.id
            LEFT JOIN agreement g ON g.application_id = a.id
            """;

    /**
     * Statut effectif (D03, RG22) : une acceptation échue est présentée EXPIREE avant le passage de la tâche.
     * {@code confirmed} associe « année:type » à l'état de la convention du stage déjà confirmé (RG23, D11).
     */
    private ApplicationRow row(java.sql.ResultSet rs, Instant now, Map<String, String> confirmed)
            throws java.sql.SQLException {
        String status = Application.effectiveStatus(rs.getString("status"), Sql.instant(rs, "expires_at"), now);
        String blocked = null;
        if ("ACCEPTEE".equals(status)) {
            String key = rs.getLong("year_id") + ":" + rs.getString("offer_type");
            if ("ARCHIVED".equals(rs.getString("year_status"))) {
                blocked = "L'année universitaire est archivée : ses données sont en lecture seule.";
            } else if (confirmed.containsKey(key)) {
                blocked = "ANNULEE".equals(confirmed.get(key))
                        ? "Votre stage confirmé de ce type a une convention annulée. Une seule confirmation par type et "
                                + "par année est permise (RG23) : contactez la coordination de votre filière pour la suite."
                        : "Vous avez déjà confirmé un stage de ce type pour cette année universitaire (RG23).";
            }
        }
        return new ApplicationRow(rs.getLong("id"), status, Sql.instant(rs, "submitted_at"),
                Sql.instant(rs, "updated_at"), Sql.instant(rs, "expires_at"), rs.getString("rejection_reason"),
                rs.getString("message"), rs.getLong("offer_id"), rs.getString("title"), rs.getString("type"),
                rs.getString("city"), Sql.date(rs, "start_date"), Sql.date(rs, "end_date"),
                rs.getString("company_name"), rs.getLong("student_id"), rs.getString("full_name"),
                rs.getString("email"), rs.getString("student_number"), rs.getString("code"), rs.getInt("level"),
                rs.getBoolean("final_year"), rs.getString("skills"), rs.getString("links"),
                rs.getLong("cv_document_id"), rs.getLong("letter_document_id"), Sql.instant(rs, "scheduled_at"),
                rs.getString("location"), rs.getString("video_link"), Sql.longOrNull(rs, "agreement_id"),
                rs.getString("agreement_status"), rs.getString("year_label"),
                "ACCEPTEE".equals(status) && blocked == null, blocked);
    }

    private Map<String, String> confirmedTypes(long studentId) {
        Map<String, String> confirmed = new HashMap<>();
        jdbc.query("""
                SELECT a.year_id, a.offer_type, g.status FROM application a LEFT JOIN agreement g ON g.application_id = a.id
                WHERE a.student_id = ? AND a.status = 'CONFIRMEE'""",
                rs -> { confirmed.put(rs.getLong(1) + ":" + rs.getString(2), rs.getString(3)); }, studentId);
        return confirmed;
    }

    /** F3.2 : toutes les candidatures de l'étudiant connecté. */
    public List<ApplicationRow> mine(Actor actor) {
        actor.require(Role.ETUDIANT);
        Instant now = time.now();
        Map<String, String> confirmed = confirmedTypes(actor.id());
        return jdbc.query(SELECT + " WHERE a.student_id = ? ORDER BY a.year_id DESC, "
                + "FIELD(a.status, 'ACCEPTEE','ENTRETIEN','EN_EXAMEN','SOUMISE','CONFIRMEE') DESC, a.updated_at DESC",
                (rs, i) -> row(rs, now, confirmed), actor.id());
    }

    /** File de l'entreprise : candidatures de ses offres (responsable uniquement). */
    public List<ApplicationRow> forCompany(Actor actor, Long offerId, String status) {
        Scopes.Membership m = scopes.requireManager(actor);
        StringBuilder where = new StringBuilder(" WHERE o.company_id = ?");
        List<Object> args = new ArrayList<>(List.of(m.companyId()));
        if (offerId != null) {
            where.append(" AND o.id = ?");
            args.add(offerId);
        }
        Instant now = time.now();
        if ("ACCEPTEE".equals(status)) {
            where.append(" AND a.status = 'ACCEPTEE' AND a.expires_at > ?");
            args.add(Sql.utc(now));
        } else if ("EXPIREE".equals(status)) {
            where.append(" AND (a.status = 'EXPIREE' OR (a.status = 'ACCEPTEE' AND a.expires_at <= ?))");
            args.add(Sql.utc(now));
        } else if (status != null && !status.isBlank()) {
            where.append(" AND a.status = ?");
            args.add(status);
        }
        return jdbc.query(SELECT + where + " ORDER BY FIELD(a.status, 'SOUMISE','EN_EXAMEN','ENTRETIEN','ACCEPTEE') DESC, "
                + "a.submitted_at, a.id", (rs, i) -> row(rs, now, Map.of()), args.toArray());
    }

    public ApplicationRow detail(Actor actor, long applicationId) {
        Instant now = time.now();
        Map<String, String> confirmed = actor.role() == Role.ETUDIANT ? confirmedTypes(actor.id()) : Map.of();
        List<ApplicationRow> rows = jdbc.query(SELECT + " WHERE a.id = ?", (rs, i) -> row(rs, now, confirmed), applicationId);
        if (rows.isEmpty()) {
            throw BusinessException.notFound("Candidature");
        }
        ApplicationRow r = rows.get(0);
        boolean allowed = switch (actor.role()) {
            case ETUDIANT -> r.studentId() == actor.id();
            case ENTREPRISE -> {
                Scopes.Membership m = scopes.requireMembership(actor);
                Long companyId = jdbc.queryForObject("SELECT company_id FROM offer WHERE id = ?", Long.class, r.offerId());
                yield m.manager() && companyId != null && companyId == m.companyId();
            }
            case COORDINATEUR -> jdbc.queryForObject("""
                    SELECT COUNT(*) FROM application a JOIN enrollment e ON e.id = a.enrollment_id
                    JOIN coordinator_program cp ON cp.program_id = e.program_id AND cp.account_id = ?
                    WHERE a.id = ?""", Long.class, actor.id(), applicationId) > 0;
            case ENSEIGNANT -> false;
        };
        if (!allowed) {
            throw BusinessException.notFound("Candidature");
        }
        return r;
    }

    public Instant now() {
        return time.now();
    }
}
