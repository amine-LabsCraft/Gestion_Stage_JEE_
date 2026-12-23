package ma.ensa.stageensa.accounts;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Projections de lecture du module comptes, filtrées par périmètre (RG6). */
@Service
public class AccountQueries {

    private final JdbcTemplate jdbc;
    private final YearService years;
    private final Scopes scopes;

    public AccountQueries(JdbcTemplate jdbc, YearService years, Scopes scopes) {
        this.jdbc = jdbc;
        this.years = years;
        this.scopes = scopes;
    }

    public record ProgramView(long id, String code, String label, int yearsCount) {
    }

    public record YearView(long id, String label, String status, boolean current) {
    }

    public record CompanyInfo(long id, String name, String status, boolean manager, String decisionReason) {
    }

    public record StudentInfo(String studentNumber, String programCode, String programLabel, int level,
                              boolean finalYear, Long cvDocumentId, String skills, String links) {
    }

    public record Me(boolean authenticated, Long id, String role, String fullName, String email, YearView currentYear,
                     List<YearView> years, CompanyInfo company, StudentInfo student, List<ProgramView> programs,
                     Integer photoVersion) {
        static Me anonymous() {
            return new Me(false, null, null, null, null, null, List.of(), null, null, List.of(), null);
        }
    }

    public List<ProgramView> programs() {
        return jdbc.query("SELECT id, code, label, years_count FROM program ORDER BY code",
                (rs, i) -> new ProgramView(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4)));
    }

    public List<YearView> yearViews() {
        return years.all().stream().map(y -> new YearView(y.id(), y.label(), y.status(), y.current())).toList();
    }

    public Me me(Actor actor) {
        if (actor == null) {
            return Me.anonymous();
        }
        YearService.Year current = years.current();
        CompanyInfo company = null;
        StudentInfo student = null;
        List<ProgramView> programs = List.of();
        if (actor.role() == Role.ENTREPRISE) {
            company = jdbc.query("""
                    SELECT c.id, c.name, c.validation_status, m.is_manager, c.decision_reason FROM company_member m
                    JOIN company c ON c.id = m.company_id WHERE m.account_id = ?""",
                    rs -> rs.next() ? new CompanyInfo(rs.getLong(1), rs.getString(2), rs.getString(3),
                            rs.getBoolean(4), rs.getString(5)) : null, actor.id());
        } else if (actor.role() == Role.ETUDIANT) {
            student = jdbc.query("""
                    SELECT s.student_number, p.code, p.label, e.level, e.final_year, s.cv_document_id,
                           s.skills, s.links
                    FROM student s JOIN enrollment e ON e.student_id = s.account_id
                    JOIN program p ON p.id = e.program_id
                    WHERE s.account_id = ? ORDER BY (e.year_id = ?) DESC, e.year_id DESC LIMIT 1""",
                    rs -> rs.next() ? new StudentInfo(rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                            rs.getBoolean(5), Sql.longOrNull(rs, "cv_document_id"), rs.getString(7),
                            rs.getString(8)) : null, actor.id(), current.id());
        } else if (actor.role() == Role.COORDINATEUR) {
            Set<Long> ids = scopes.coordinatorPrograms(actor.id());
            programs = programs().stream().filter(p -> ids.contains(p.id())).toList();
        }
        Integer photo = jdbc.query("SELECT photo_version FROM account_profile WHERE account_id = ? AND photo IS NOT NULL",
                rs -> rs.next() ? rs.getInt(1) : null, actor.id());
        return new Me(true, actor.id(), actor.role().name(), actor.name(), actor.email(),
                new YearView(current.id(), current.label(), current.status(), true), yearViews(), company, student,
                programs, photo);
    }

    public record AccountRow(long id, String email, String fullName, String role, boolean active, Instant createdAt,
                             String detail, String programCode, Long companyId, String companyStatus,
                             boolean invitationPending) {
    }

    public record AccountPage(List<AccountRow> items, int page, int size, long total) {
    }

    /** Liste des comptes pour la coordination : étudiants de ses filières, entreprises et enseignants. */
    public AccountPage list(Actor actor, String role, String q, Boolean active, int page, int size) {
        Set<Long> programs = scopes.programsOf(actor);
        YearService.Year current = years.current();
        StringBuilder where = new StringBuilder(" WHERE a.role <> 'COORDINATEUR'");
        List<Object> args = new ArrayList<>();
        args.add(current.id());
        if (programs.isEmpty()) {
            where.append(" AND a.role <> 'ETUDIANT'");
        } else {
            where.append(" AND (a.role <> 'ETUDIANT' OR e.program_id IN (").append(Sql.placeholders(programs)).append("))");
        }
        List<Object> filterArgs = new ArrayList<>(programs);
        if (role != null && !role.isBlank()) {
            where.append(" AND a.role = ?");
            filterArgs.add(role);
        }
        if (active != null) {
            where.append(" AND a.active = ?");
            filterArgs.add(active);
        }
        if (q != null && !q.isBlank()) {
            where.append(" AND (a.full_name LIKE ? OR a.email LIKE ? OR s.student_number LIKE ? OR c.name LIKE ?)");
            String like = "%" + q.trim() + "%";
            filterArgs.add(like);
            filterArgs.add(like);
            filterArgs.add(like);
            filterArgs.add(like);
        }
        args.addAll(filterArgs);
        // Espace initial explicite (un bloc de texte retire l'indentation commune).
        String from = " " + """
                 FROM account a
                 LEFT JOIN student s ON s.account_id = a.id
                 LEFT JOIN enrollment e ON e.student_id = a.id AND e.year_id = ?
                 LEFT JOIN program p ON p.id = e.program_id
                 LEFT JOIN company_member m ON m.account_id = a.id
                 LEFT JOIN company c ON c.id = m.company_id
                 LEFT JOIN teacher t ON t.account_id = a.id""";
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        pageArgs.addFirst(actor.id());
        List<AccountRow> items = jdbc.query("""
                SELECT a.id, a.email, a.full_name, a.role, a.active, a.created_at,
                       CASE a.role WHEN 'ETUDIANT' THEN CONCAT(CONVERT(s.student_number USING utf8mb4), ' · niveau ', CAST(e.level AS CHAR))
                                   WHEN 'ENTREPRISE' THEN CONCAT(c.name, IF(m.is_manager = 1, ' · responsable', ' · tuteur'))
                                   WHEN 'ENSEIGNANT' THEN t.department END AS detail,
                       p.code, c.id AS company_id, c.validation_status,
                       (a.active = 1 AND a.role = 'ENSEIGNANT' AND a.password_changed_at IS NULL AND EXISTS (
                          SELECT 1 FROM account_token t0
                          JOIN coordinator_program origin ON origin.account_id = t0.created_by
                          JOIN coordinator_program caller ON caller.program_id = origin.program_id
                          WHERE caller.account_id = ? AND t0.id = (
                             SELECT MIN(x.id) FROM account_token x WHERE x.account_id = a.id
                             AND x.purpose = 'INVITATION'))) AS invitation_pending""" + from + where
                + " ORDER BY a.role, a.full_name, a.id LIMIT ? OFFSET ?",
                (rs, i) -> new AccountRow(rs.getLong("id"), rs.getString("email"), rs.getString("full_name"),
                        rs.getString("role"), rs.getBoolean("active"), Sql.instant(rs, "created_at"),
                        rs.getString("detail"), rs.getString("code"), Sql.longOrNull(rs, "company_id"),
                        rs.getString("validation_status"), rs.getBoolean("invitation_pending")),
                pageArgs.toArray());
        return new AccountPage(items, page, size, total == null ? 0 : total);
    }

    public record CompanyRow(long id, String name, String sector, String city, String status, String manager,
                             String managerEmail, Instant createdAt, String decisionReason) {
    }

    public List<CompanyRow> companies(String status) {
        return jdbc.query("""
                SELECT c.id, c.name, c.sector, c.city, c.validation_status, a.full_name, a.email, c.created_at,
                       c.decision_reason
                FROM company c
                LEFT JOIN company_member m ON m.company_id = c.id AND m.is_manager = 1
                LEFT JOIN account a ON a.id = m.account_id
                WHERE (? IS NULL OR c.validation_status = ?) ORDER BY c.created_at DESC, c.id""",
                (rs, i) -> new CompanyRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getString(7), Sql.instant(rs, "created_at"),
                        rs.getString(9)), status, status);
    }

    public record MemberRow(long id, String fullName, String email, boolean manager, String jobTitle, boolean active,
                            boolean invitationPending) {
    }

    public List<MemberRow> members(long companyId) {
        return jdbc.query("""
                SELECT a.id, a.full_name, a.email, m.is_manager, m.job_title, a.active,
                       (a.active = 1 AND a.password_changed_at IS NULL AND EXISTS (
                         SELECT 1 FROM account_token t WHERE t.account_id = a.id AND t.purpose = 'INVITATION'))
                FROM company_member m
                JOIN account a ON a.id = m.account_id WHERE m.company_id = ? ORDER BY m.is_manager DESC, a.full_name""",
                (rs, i) -> new MemberRow(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBoolean(4),
                        rs.getString(5), rs.getBoolean(6), rs.getBoolean(7)), companyId);
    }

    public record TeacherLoad(long id, String fullName, String email, String department, boolean active, int supervised,
                              int maxSupervised, int juries) {
    }

    /** Charge des enseignants pour une année (F5.1, F7.3). */
    public List<TeacherLoad> teacherLoads(long yearId, int maxSupervised) {
        return jdbc.query("""
                SELECT a.id, a.full_name, a.email, t.department, a.active,
                       (SELECT COUNT(DISTINCT g.student_id) FROM supervision s JOIN agreement g ON g.id = s.agreement_id
                         WHERE s.teacher_id = a.id AND s.year_id = ? AND s.ended_at IS NULL AND g.status <> 'ANNULEE') AS supervised,
                       (SELECT COUNT(*) FROM jury_member j JOIN defense d ON d.id = j.defense_id
                         WHERE j.teacher_id = a.id AND d.year_id = ?) AS juries
                FROM teacher t JOIN account a ON a.id = t.account_id ORDER BY a.full_name""",
                (rs, i) -> new TeacherLoad(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBoolean(5), rs.getInt(6), maxSupervised, rs.getInt(7)), yearId, yearId);
    }
}
