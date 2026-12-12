package ma.ensa.stageensa.agreements;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import ma.ensa.stageensa.defenses.DefenseService;
import ma.ensa.stageensa.defenses.GradeCalculator;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Lectures du dossier de stage (convention, suivi, évaluation) selon les rôles contextuels (RG6). */
@Service
public class AgreementQueries {

    private final JdbcTemplate jdbc;
    private final Scopes scopes;
    private final AgreementAccess access;

    private final DefenseService defenses;

    public AgreementQueries(JdbcTemplate jdbc, Scopes scopes, AgreementAccess access, DefenseService defenses) {
        this.defenses = defenses;
        this.jdbc = jdbc;
        this.scopes = scopes;
        this.access = access;
    }

    public record AgreementRow(long id, String status, String reference, String offerType, String subject,
                               LocalDate startDate, LocalDate endDate, long studentId, String studentName,
                               String studentNumber, String programCode, long companyId, String companyName,
                               String companyCity, Long tutorId, String tutorName, Long supervisorId,
                               String supervisorName, String yearLabel, boolean yearArchived, Instant submittedAt,
                               Instant validatedAt, Instant signedAt, Long defenseId, String defenseStatus) {
    }

    private static final String SELECT = """
            SELECT g.id, g.status, g.reference, g.offer_type, g.subject, g.start_date, g.end_date,
                   g.student_id, sa.full_name AS student_name, s.student_number, p.code AS program_code,
                   c.id AS company_id, c.name AS company_name, c.city, g.tutor_account_id, ta.full_name AS tutor_name,
                   sup.teacher_id, supa.full_name AS supervisor_name, y.label AS year_label, y.status AS year_status,
                   g.submitted_at, g.validated_at, g.signed_at, d.id AS defense_id, d.status AS defense_status
            FROM agreement g
            JOIN account sa ON sa.id = g.student_id
            JOIN student s ON s.account_id = g.student_id
            JOIN program p ON p.id = g.program_id
            JOIN company c ON c.id = g.company_id
            JOIN academic_year y ON y.id = g.year_id
            LEFT JOIN account ta ON ta.id = g.tutor_account_id
            LEFT JOIN supervision sup ON sup.agreement_id = g.id AND sup.ended_at IS NULL
            LEFT JOIN account supa ON supa.id = sup.teacher_id
            LEFT JOIN defense d ON d.agreement_id = g.id
            """;

    private AgreementRow row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new AgreementRow(rs.getLong("id"), rs.getString("status"), rs.getString("reference"),
                rs.getString("offer_type"), rs.getString("subject"), Sql.date(rs, "start_date"), Sql.date(rs, "end_date"),
                rs.getLong("student_id"), rs.getString("student_name"), rs.getString("student_number"),
                rs.getString("program_code"), rs.getLong("company_id"), rs.getString("company_name"), rs.getString("city"),
                Sql.longOrNull(rs, "tutor_account_id"), rs.getString("tutor_name"), Sql.longOrNull(rs, "teacher_id"),
                rs.getString("supervisor_name"), rs.getString("year_label"), "ARCHIVED".equals(rs.getString("year_status")),
                Sql.instant(rs, "submitted_at"), Sql.instant(rs, "validated_at"), Sql.instant(rs, "signed_at"),
                Sql.longOrNull(rs, "defense_id"), rs.getString("defense_status"));
    }

    /** Liste filtrée par périmètre : titulaire, entreprise (responsable ou tuteur), encadrant, filières du coordinateur. */
    public List<AgreementRow> list(Actor actor, Long yearId, String status) {
        return list(actor, yearId, null, status, null);
    }

    /**
     * Liste complète des dossiers autorisés, filtrée côté serveur (année, filière, état, recherche) avant tout tri ;
     * ordre stable départagé par identifiant. Une filière hors périmètre ne renvoie rien (RG6).
     */
    public List<AgreementRow> list(Actor actor, Long yearId, Long programId, String status, String q) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        switch (actor.role()) {
            case ETUDIANT -> {
                where.append(" AND g.student_id = ?");
                args.add(actor.id());
            }
            case ENTREPRISE -> {
                var m = scopes.membership(actor.id()).orElseThrow(() -> BusinessException.forbidden("Compte entreprise requis."));
                where.append(" AND g.company_id = ?");
                args.add(m.companyId());
                if (!m.manager()) {
                    where.append(" AND g.tutor_account_id = ?");
                    args.add(actor.id());
                }
            }
            case ENSEIGNANT -> {
                where.append(" AND (sup.teacher_id = ? OR EXISTS (SELECT 1 FROM jury_member j WHERE j.defense_id = d.id AND j.teacher_id = ?))");
                args.add(actor.id());
                args.add(actor.id());
            }
            case COORDINATEUR -> {
                Set<Long> programs = new java.util.TreeSet<>(scopes.coordinatorPrograms(actor.id()));
                if (programId != null) {
                    programs.retainAll(Set.of(programId));
                }
                if (programs.isEmpty()) {
                    return List.of();
                }
                where.append(" AND g.program_id IN (").append(Sql.placeholders(programs)).append(")");
                args.addAll(programs);
            }
        }
        if (programId != null && actor.role() != ma.ensa.stageensa.shared.security.Role.COORDINATEUR) {
            where.append(" AND g.program_id = ?");
            args.add(programId);
        }
        if (yearId != null) {
            where.append(" AND g.year_id = ?");
            args.add(yearId);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND g.status = ?");
            args.add(status);
        }
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            where.append(" AND (sa.full_name LIKE ? OR c.name LIKE ? OR CONVERT(g.reference USING utf8mb4) LIKE ? OR CONVERT(s.student_number USING utf8mb4) LIKE ?)");
            args.addAll(List.of(like, like, like, like));
        }
        return jdbc.query(SELECT + where + " ORDER BY g.start_date DESC, g.id DESC", (rs, i) -> row(rs),
                args.toArray());
    }

    public record ReportComment(long id, String authorName, String authorRole, String body, Instant createdAt) {
    }

    public record Report(long id, String kind, String title, long documentId, Instant submittedAt,
                         List<ReportComment> comments) {
    }

    public record Amendment(long id, int version, String reason, LocalDate newEndDate, String newSubject,
                            String newMissions, Long newTutorId, BigDecimal newStipend, String status, Instant requestedAt,
                            Instant decidedAt, String decisionReason) {
    }

    public record Criterion(long id, String code, String label, BigDecimal score) {
    }

    public record Evaluation(BigDecimal average, String comment, Instant submittedAt, List<Criterion> criteria) {
    }

    public record SupervisionHistory(long teacherId, String teacherName, Instant assignedAt, Instant endedAt) {
    }

    public record AgreementDetail(AgreementRow summary, String missions, boolean hasStipend, BigDecimal monthlyStipend,
                                  int submissionRound, String refusalReason, String cancelReason,
                                  Long generatedDocumentId, Long signedDocumentId, Set<AgreementAccess.Relation> relations,
                                  List<Report> reports, List<Amendment> amendments, Evaluation evaluation,
                                  List<Criterion> grid, List<SupervisionHistory> supervisions,
                                  TutorResult tutorResult) {
    }

    /** D04, RG37, RG41, RG42 : résultat d'un stage hors PFE, déterminé par la seule évaluation du tuteur. */
    public record TutorResult(BigDecimal finalGrade, String mention, boolean admitted) {
    }

    public AgreementDetail detail(Actor actor, long id) {
        Set<AgreementAccess.Relation> rel = access.relations(actor, id);
        if (rel.isEmpty()) {
            throw BusinessException.notFound("Dossier de stage");
        }
        AgreementRow summary = jdbc.query(SELECT + " WHERE g.id = ?", rs -> rs.next() ? row(rs) : null, id);
        var extra = jdbc.queryForMap("""
                SELECT missions, has_stipend, monthly_stipend, submission_round, refusal_reason, cancel_reason,
                       generated_document_id, signed_document_id FROM agreement WHERE id = ?""", id);
        List<Report> reports = new ArrayList<>();
        jdbc.query("SELECT id, kind, title, document_id, submitted_at FROM progress_report WHERE agreement_id = ? "
                + "ORDER BY submitted_at DESC, id DESC", rs -> {
            long rid = rs.getLong("id");
            reports.add(new Report(rid, rs.getString("kind"), rs.getString("title"), rs.getLong("document_id"),
                    Sql.instant(rs, "submitted_at"), jdbc.query("""
                            SELECT c.id, a.full_name, c.author_role, c.body, c.created_at FROM report_comment c
                            JOIN account a ON a.id = c.author_account_id WHERE c.report_id = ? ORDER BY c.created_at, c.id""",
                            (r2, i) -> new ReportComment(r2.getLong(1), r2.getString(2), r2.getString(3), r2.getString(4),
                                    Sql.instant(r2, "created_at")), rid)));
        }, id);
        List<Amendment> amendments = jdbc.query("""
                SELECT id, version_no, reason, new_end_date, new_subject, new_missions, new_tutor_id, new_stipend, status,
                       requested_at, decided_at, decision_reason FROM agreement_amendment WHERE agreement_id = ?
                ORDER BY version_no""", (rs, i) -> new Amendment(rs.getLong(1), rs.getInt(2), rs.getString(3),
                Sql.date(rs, "new_end_date"), rs.getString(5), rs.getString(6), Sql.longOrNull(rs, "new_tutor_id"),
                rs.getBigDecimal(8), rs.getString(9), Sql.instant(rs, "requested_at"), Sql.instant(rs, "decided_at"),
                rs.getString(12)), id);
        Evaluation evaluation = jdbc.query("""
                SELECT id, average, comment, submitted_at FROM tutor_evaluation WHERE agreement_id = ?""", rs -> {
            if (!rs.next()) {
                return null;
            }
            long eid = rs.getLong(1);
            return new Evaluation(rs.getBigDecimal(2), rs.getString(3), Sql.instant(rs, "submitted_at"), jdbc.query("""
                    SELECT c.id, c.code, c.label, s.score FROM criterion_score s JOIN criterion c ON c.id = s.criterion_id
                    WHERE s.evaluation_id = ? ORDER BY c.position""", (r2, i) -> new Criterion(r2.getLong(1),
                    r2.getString(2), r2.getString(3), r2.getBigDecimal(4)), eid));
        }, id);
        List<Criterion> grid = jdbc.query("SELECT id, code, label FROM criterion WHERE active = 1 ORDER BY position",
                (rs, i) -> new Criterion(rs.getLong(1), rs.getString(2), rs.getString(3), null));
        List<SupervisionHistory> supervisions = jdbc.query("""
                SELECT s.teacher_id, a.full_name, s.assigned_at, s.ended_at FROM supervision s JOIN account a ON a.id = s.teacher_id
                WHERE s.agreement_id = ? ORDER BY s.assigned_at""", (rs, i) -> new SupervisionHistory(rs.getLong(1),
                rs.getString(2), Sql.instant(rs, "assigned_at"), Sql.instant(rs, "ended_at")), id);
        return new AgreementDetail(summary, (String) extra.get("missions"), truthy(extra.get("has_stipend")),
                (BigDecimal) extra.get("monthly_stipend"), ((Number) extra.get("submission_round")).intValue(),
                (String) extra.get("refusal_reason"), (String) extra.get("cancel_reason"),
                toLong(extra.get("generated_document_id")), toLong(extra.get("signed_document_id")), rel, reports,
                amendments, evaluation, grid, supervisions, tutorResult(summary, evaluation != null));
    }

    private TutorResult tutorResult(AgreementRow summary, boolean evaluated) {
        if (!evaluated || "PFE".equals(summary.offerType())) {
            return null;
        }
        BigDecimal tutor = defenses.tutorExact(summary.id());
        if (tutor == null) {
            return null;
        }
        long yearId = jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, summary.id());
        var r = GradeCalculator.tutorOnly(tutor, defenses.thresholds(yearId));
        return new TutorResult(r.finalRounded(), r.mention().name(), r.admitted());
    }

    private static Long toLong(Object o) {
        return o == null ? null : ((Number) o).longValue();
    }

    private static boolean truthy(Object o) {
        return o instanceof Boolean b ? b : o instanceof Number n && n.intValue() == 1;
    }
}
