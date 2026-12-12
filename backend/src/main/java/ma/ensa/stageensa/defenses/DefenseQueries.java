package ma.ensa.stageensa.defenses;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Lectures des soutenances : file du coordinateur, jurys de l'enseignant, soutenance de l'étudiant (RG6). */
@Service
public class DefenseQueries {

    private final JdbcTemplate jdbc;
    private final Scopes scopes;
    private final DefenseService service;

    public DefenseQueries(JdbcTemplate jdbc, Scopes scopes, DefenseService service) {
        this.jdbc = jdbc;
        this.scopes = scopes;
        this.service = service;
    }

    public record DefenseRow(long agreementId, String reference, String studentName, String programCode, String subject,
                             String companyName, LocalDate endDate, boolean finalReport, Long finalReportDocumentId,
                             boolean tutorEvaluated, Long supervisorId, String supervisorName, Long defenseId,
                             String status, Long roomId, String roomCode, Instant startsAt, Instant endsAt,
                             String juryRole, BigDecimal myGrade, BigDecimal finalGrade, String mention,
                             DefenseReadiness.State readiness, List<DefenseReadiness.Missing> missing) {
    }

    private static final String SELECT = """
            SELECT g.id AS agreement_id, g.reference, sa.full_name AS student_name, p.code AS program_code, g.subject,
                   c.name AS company_name, g.end_date,
                   fr.document_id AS final_doc, (te.id IS NOT NULL) AS tutor_evaluated,
                   sup.teacher_id AS supervisor_id, supa.full_name AS supervisor_name,
                   d.id AS defense_id, d.status, d.room_id, r.code AS room_code, d.starts_at, d.ends_at,
                   jm.jury_role, jg.grade AS my_grade,
                   (SELECT m.final_grade FROM minutes m WHERE m.defense_id = d.id ORDER BY m.version_no DESC LIMIT 1) AS final_grade,
                   (SELECT m.mention FROM minutes m WHERE m.defense_id = d.id ORDER BY m.version_no DESC LIMIT 1) AS mention
            FROM agreement g
            JOIN account sa ON sa.id = g.student_id
            JOIN program p ON p.id = g.program_id
            JOIN company c ON c.id = g.company_id
            LEFT JOIN progress_report fr ON fr.agreement_id = g.id AND fr.kind = 'FINAL'
            LEFT JOIN tutor_evaluation te ON te.agreement_id = g.id
            LEFT JOIN supervision sup ON sup.agreement_id = g.id AND sup.ended_at IS NULL
            LEFT JOIN account supa ON supa.id = sup.teacher_id
            LEFT JOIN defense d ON d.agreement_id = g.id
            LEFT JOIN room r ON r.id = d.room_id
            LEFT JOIN jury_member jm ON jm.defense_id = d.id AND jm.teacher_id = ?
            LEFT JOIN jury_grade jg ON jg.defense_id = d.id AND jg.teacher_id = ?
            WHERE g.offer_type = 'PFE' AND g.status = 'SIGNEE'
            """;

    public List<DefenseRow> list(Actor actor, Long yearId) {
        return list(actor, yearId, null);
    }

    /** Liste complète autorisée, filtrée côté serveur par année et filière (hors périmètre : vide, RG6), ordre stable. */
    public List<DefenseRow> list(Actor actor, Long yearId, Long programId) {
        StringBuilder sql = new StringBuilder(SELECT);
        List<Object> args = new ArrayList<>(List.of(actor.id(), actor.id()));
        if (programId != null) {
            sql.append(" AND g.program_id = ?");
            args.add(programId);
        }
        if (actor.role() == Role.COORDINATEUR) {
            Set<Long> programs = scopes.coordinatorPrograms(actor.id());
            if (programs.isEmpty()) {
                return List.of();
            }
            sql.append(" AND g.program_id IN (").append(Sql.placeholders(programs)).append(")");
            args.addAll(programs);
        } else if (actor.role() == Role.ENSEIGNANT) {
            sql.append(" AND jm.teacher_id IS NOT NULL");
        } else if (actor.role() == Role.ETUDIANT) {
            sql.append(" AND g.student_id = ?");
            args.add(actor.id());
        } else {
            return List.of();
        }
        if (yearId != null) {
            sql.append(" AND g.year_id = ?");
            args.add(yearId);
        }
        sql.append(" ORDER BY d.starts_at IS NULL, d.starts_at, g.end_date, g.id");
        boolean coordinator = actor.role() == Role.COORDINATEUR;
        return jdbc.query(sql.toString(), (rs, i) -> row(rs, coordinator), args.toArray());
    }

    private static DefenseRow row(java.sql.ResultSet rs, boolean coordinator) throws java.sql.SQLException {
        var readiness = DefenseReadiness.of(rs.getString("status"), rs.getObject("supervisor_id") != null,
                rs.getObject("final_doc") != null);
        return new DefenseRow(rs.getLong("agreement_id"), rs.getString("reference"),
                rs.getString("student_name"), rs.getString("program_code"), rs.getString("subject"),
                rs.getString("company_name"), Sql.date(rs, "end_date"), rs.getObject("final_doc") != null,
                Sql.longOrNull(rs, "final_doc"), rs.getBoolean("tutor_evaluated"), Sql.longOrNull(rs, "supervisor_id"),
                rs.getString("supervisor_name"), Sql.longOrNull(rs, "defense_id"), rs.getString("status"),
                Sql.longOrNull(rs, "room_id"), rs.getString("room_code"), Sql.instant(rs, "starts_at"),
                Sql.instant(rs, "ends_at"), rs.getString("jury_role"), rs.getBigDecimal("my_grade"),
                coordinator || "PV_VALIDE".equals(rs.getString("status")) ? rs.getBigDecimal("final_grade") : null,
                coordinator || "PV_VALIDE".equals(rs.getString("status")) ? rs.getString("mention") : null,
                readiness.state(), readiness.missing());
    }

    public record JuryMember(long teacherId, String name, String role) {
    }

    public record AmendmentRow(long id, long teacherId, String teacherName, BigDecimal newGrade, String reason,
                               String status, Instant requestedAt, Instant decidedAt, String decisionReason) {
    }

    public record DefenseDetail(long id, long agreementId, String status, Long roomId, String roomLabel, Instant startsAt,
                                Instant endsAt, List<JuryMember> jury, DefenseService.MinutesView minutes,
                                List<AmendmentRow> amendments, boolean juror, BigDecimal myGrade) {
    }

    /** Le coordinateur voit le calcul ; le juré voit sa note et le PV validé ; l'étudiant voit le PV validé. */
    public DefenseDetail detail(Actor actor, long defenseId) {
        DefenseService.DefenseRow d = service.readable(actor, defenseId);
        List<JuryMember> jury = jdbc.query("""
                SELECT j.teacher_id, a.full_name, j.jury_role FROM jury_member j JOIN account a ON a.id = j.teacher_id
                WHERE j.defense_id = ? ORDER BY FIELD(j.jury_role, 'PRESIDENT', 'ENCADRANT', 'MEMBRE')""",
                (rs, i) -> new JuryMember(rs.getLong(1), rs.getString(2), rs.getString(3)), defenseId);
        String room = d.roomId() == null ? null
                : jdbc.queryForObject("SELECT CONCAT(CONVERT(code USING utf8mb4), ' – ', label) FROM room WHERE id = ?", String.class, d.roomId());
        boolean juror = service.isJuror(actor, defenseId);
        boolean coordinator = actor.role() == Role.COORDINATEUR;
        DefenseService.MinutesView minutes = service.minutes(d);
        if (!coordinator && !minutes.validated()) {
            minutes = null;
        } else if (!coordinator && actor.role() == Role.ETUDIANT) {
            minutes = new DefenseService.MinutesView(minutes.minutesId(), minutes.version(), true, minutes.expectedGrades(),
                    minutes.enteredGrades(), true, minutes.juryAverage(), minutes.tutorGrade(), minutes.juryWeight(),
                    minutes.tutorWeight(), minutes.finalGrade(), minutes.mention(), minutes.admitted(),
                    minutes.documentId(), List.of());
        }
        List<AmendmentRow> amendments = coordinator || juror ? jdbc.query("""
                SELECT ga.id, ga.teacher_id, a.full_name, ga.new_grade, ga.reason, ga.status, ga.requested_at,
                       ga.decided_at, ga.decision_reason
                FROM grade_amendment ga JOIN account a ON a.id = ga.teacher_id
                WHERE ga.defense_id = ? AND (? OR ga.teacher_id = ?) ORDER BY ga.requested_at DESC""",
                (rs, i) -> new AmendmentRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getBigDecimal(4),
                        rs.getString(5), rs.getString(6), Sql.instant(rs, "requested_at"), Sql.instant(rs, "decided_at"),
                        rs.getString(9)), defenseId, coordinator, actor.id()) : List.of();
        BigDecimal myGrade = juror ? jdbc.query("SELECT grade FROM jury_grade WHERE defense_id = ? AND teacher_id = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null, defenseId, actor.id()) : null;
        return new DefenseDetail(d.id(), d.agreementId(), d.status(), d.roomId(), room, d.startsAt(), d.endsAt(), jury,
                minutes, amendments, juror, myGrade);
    }

    public record Room(long id, String code, String label, int capacity) {
    }

    public List<Room> rooms() {
        return jdbc.query("SELECT id, code, label, capacity FROM room WHERE active = 1 ORDER BY code",
                (rs, i) -> new Room(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4)));
    }

    public record Booking(String resource, long resourceId, String label, Long defenseId, Instant startsAt,
                          Instant endsAt, String reason) {
    }

    /** Occupation des salles et des enseignants sur une période, pour la planification (coordinateur). */
    public List<Booking> occupancy(Instant from, Instant to) {
        List<Booking> out = new ArrayList<>(jdbc.query("""
                SELECT b.room_id, r.code, b.defense_id, b.starts_at, b.ends_at FROM room_booking b JOIN room r ON r.id = b.room_id
                WHERE b.starts_at < ? AND b.ends_at > ? ORDER BY b.starts_at""",
                (rs, i) -> new Booking("SALLE", rs.getLong(1), rs.getString(2), rs.getLong(3),
                        Sql.instant(rs, "starts_at"), Sql.instant(rs, "ends_at"), null), Sql.utc(to), Sql.utc(from)));
        out.addAll(jdbc.query("""
                SELECT b.teacher_id, a.full_name, b.defense_id, b.starts_at, b.ends_at, b.reason FROM teacher_booking b
                JOIN account a ON a.id = b.teacher_id WHERE b.starts_at < ? AND b.ends_at > ? ORDER BY b.starts_at""",
                (rs, i) -> new Booking(rs.getObject(3) == null ? "INDISPONIBILITE" : "JURE", rs.getLong(1),
                        rs.getString(2), Sql.longOrNull(rs, "defense_id"), Sql.instant(rs, "starts_at"),
                        Sql.instant(rs, "ends_at"), rs.getString(6)), Sql.utc(to), Sql.utc(from)));
        return out;
    }

    public List<Booking> myUnavailabilities(Actor actor) {
        return jdbc.query("""
                SELECT id, starts_at, ends_at, reason FROM teacher_booking
                WHERE teacher_id = ? AND defense_id IS NULL ORDER BY starts_at DESC""",
                (rs, i) -> new Booking("INDISPONIBILITE", rs.getLong(1), actor.name(), null, Sql.instant(rs, "starts_at"),
                        Sql.instant(rs, "ends_at"), rs.getString(4)), actor.id());
    }
}
