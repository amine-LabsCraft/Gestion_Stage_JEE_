package ma.ensa.stageensa.internships;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.agreements.Agreement;
import ma.ensa.stageensa.agreements.AgreementAccess;
import ma.ensa.stageensa.agreements.AgreementRepository;
import ma.ensa.stageensa.agreements.AgreementStatus;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Module 5 et F6.1 : rapports d'avancement, commentaires, rapport final et évaluation du tuteur (RG33 à RG36, RG38). */
@Service
public class InternshipService {

    private final AgreementRepository agreements;
    private final AgreementAccess access;
    private final YearService years;
    private final ParameterService parameters;
    private final DocumentService documents;
    private final NotificationService notifications;
    private final AuditService audit;
    private final SchoolTime time;
    private final JdbcTemplate jdbc;

    public InternshipService(AgreementRepository agreements, AgreementAccess access, YearService years,
                             ParameterService parameters, DocumentService documents, NotificationService notifications,
                             AuditService audit, SchoolTime time, JdbcTemplate jdbc) {
        this.agreements = agreements;
        this.access = access;
        this.years = years;
        this.parameters = parameters;
        this.documents = documents;
        this.notifications = notifications;
        this.audit = audit;
        this.time = time;
        this.jdbc = jdbc;
    }

    private Agreement signed(Actor actor, long agreementId, AgreementAccess.Relation... allowed) {
        access.require(actor, agreementId, allowed);
        years.lockForMutation(jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, agreementId));
        Agreement g = agreements.lockById(agreementId).orElseThrow();
        if (g.getStatus() != AgreementStatus.SIGNEE) {
            throw BusinessException.conflict("AGREEMENT_NOT_SIGNED",
                    "Le stage ne peut pas commencer sans convention signée (RG27).");
        }
        return g;
    }

    /** F5.2, RG34 : dépôt entre la date de début et la fin + tolérance paramétrée. */
    @Transactional
    public long uploadReport(Actor actor, long agreementId, String title, MultipartFile file) {
        Agreement g = signed(actor, agreementId, AgreementAccess.Relation.STUDENT);
        LocalDate today = time.today();
        int grace = parameters.rules(g.getYearId()).get(RuleKey.REPORT_GRACE_DAYS);
        if (today.isBefore(g.getStartDate()) || today.isAfter(g.getEndDate().plusDays(grace))) {
            throw BusinessException.conflict("REPORT_WINDOW_CLOSED",
                    "Dépôt possible du " + g.getStartDate() + " au " + g.getEndDate().plusDays(grace) + " inclus.");
        }
        if (title == null || title.isBlank() || title.length() > 200) {
            throw BusinessException.invalidField("title", "Titre obligatoire (200 caractères au plus).");
        }
        long doc = documents.storeUpload("RAPPORT", file, actor.id(), DocumentService.DEFAULT_MAX_BYTES, "file");
        long id = insertReport(agreementId, "AVANCEMENT", title.trim(), doc);
        notifyFollowers(g, "report:" + id + ":submitted", "Nouveau rapport d'avancement",
                "Rapport « " + title.trim() + " » déposé par " + name(g.getStudentId()) + ".");
        return id;
    }

    /** F5.3, RG35 : commentaire horodaté de l'encadrant ou du tuteur, sans suppression possible. */
    @Transactional
    public long comment(Actor actor, long agreementId, long reportId, String body) {
        Long owner = jdbc.query("SELECT agreement_id FROM progress_report WHERE id = ?",
                rs -> rs.next() ? rs.getLong(1) : null, reportId);
        if (owner == null || owner != agreementId) {
            throw BusinessException.notFound("Rapport");
        }
        var rel = access.require(actor, agreementId, AgreementAccess.Relation.SUPERVISOR, AgreementAccess.Relation.TUTOR);
        Agreement g = agreements.findById(agreementId).orElseThrow();
        years.lockForMutation(g.getYearId());
        if (body == null || body.isBlank() || body.length() > 4000) {
            throw BusinessException.invalidField("body", "Commentaire obligatoire (4000 caractères au plus).");
        }
        String role = rel.contains(AgreementAccess.Relation.SUPERVISOR) ? "ENCADRANT" : "TUTEUR";
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO report_comment (report_id, author_account_id, author_role, body, created_at)
                    VALUES (?, ?, ?, ?, ?)""", new String[] {"id"});
            ps.setLong(1, reportId);
            ps.setLong(2, actor.id());
            ps.setString(3, role);
            ps.setString(4, body.trim());
            ps.setObject(5, Sql.utc(time.now()));
            return ps;
        }, key);
        long id = key.getKey().longValue();
        notifications.notify(g.getStudentId(), "comment:" + id, "Nouveau commentaire",
                (role.equals("ENCADRANT") ? "Votre encadrant" : "Votre tuteur") + " a commenté votre rapport.",
                "/dossiers/" + agreementId);
        return id;
    }

    /** F6.1, RG38 : rapport final PDF, taille maximale paramétrée (20 Mo par défaut). */
    @Transactional
    public long uploadFinalReport(Actor actor, long agreementId, String title, MultipartFile file) {
        Agreement g = signed(actor, agreementId, AgreementAccess.Relation.STUDENT);
        int maxMb = parameters.rules(g.getYearId()).get(RuleKey.FINAL_REPORT_MAX_MB);
        String defense = jdbc.query("SELECT status FROM defense WHERE agreement_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, agreementId);
        if (defense != null && !"JURY_CONSTITUE".equals(defense)) {
            throw BusinessException.conflict("DEFENSE_ALREADY_SCHEDULED",
                    "La soutenance est programmée : le rapport final ne peut plus être remplacé.");
        }
        long doc = documents.storeUpload("RAPPORT_FINAL", file, actor.id(), maxMb * 1024L * 1024L, "file");
        String t = title == null || title.isBlank() ? "Rapport final" : title.trim();
        Long existing = jdbc.query("SELECT id FROM progress_report WHERE agreement_id = ? AND kind = 'FINAL'",
                rs -> rs.next() ? rs.getLong(1) : null, agreementId);
        long id;
        if (existing != null) {
            jdbc.update("UPDATE progress_report SET document_id = ?, title = ?, submitted_at = ? WHERE id = ?", doc, t,
                    Sql.utc(time.now()), existing);
            id = existing;
            audit.record(actor, "RAPPORT_FINAL_REMPLACE", "CONVENTION", agreementId, g.getYearId(), g.getProgramId(),
                    null, t);
        } else {
            id = insertReport(agreementId, "FINAL", t, doc);
            audit.record(actor, "RAPPORT_FINAL_DEPOSE", "CONVENTION", agreementId, g.getYearId(), g.getProgramId(),
                    null, t);
        }
        notifyFollowers(g, "final-report:" + agreementId + ":" + doc, "Rapport final déposé",
                name(g.getStudentId()) + " a déposé son rapport final.");
        notifications.notifyAll(notifications.coordinatorsOf(g.getProgramId()), "final-report:" + agreementId + ":"
                + doc, "Rapport final déposé", name(g.getStudentId()) + " a déposé son rapport final.",
                "/coordination/soutenances");
        return id;
    }

    /** F5.4, RG36 : évaluation unique par le tuteur après la date de fin, chaque critère noté de 0 au barème. */
    @Transactional
    public BigDecimal evaluate(Actor actor, long agreementId, Map<Long, BigDecimal> scores, String comment) {
        Agreement g = signed(actor, agreementId, AgreementAccess.Relation.TUTOR);
        if (!time.today().isAfter(g.getEndDate())) {
            throw BusinessException.conflict("EVALUATION_TOO_EARLY",
                    "L'évaluation est possible après la date de fin du stage (" + g.getEndDate() + ").");
        }
        Long existing = jdbc.queryForObject("SELECT COUNT(*) FROM tutor_evaluation WHERE agreement_id = ?", Long.class,
                agreementId);
        if (existing != null && existing > 0) {
            throw BusinessException.conflict("EVALUATION_EXISTS", "Ce stage a déjà été évalué par le tuteur.");
        }
        int max = parameters.rules(g.getYearId()).get(RuleKey.GRADE_MAX);
        List<Long> criteria = jdbc.queryForList("SELECT id FROM criterion WHERE active = 1 ORDER BY position", Long.class);
        if (scores == null || !scores.keySet().containsAll(criteria) || scores.size() != criteria.size()) {
            throw BusinessException.invalidField("scores", "Notez chacun des " + criteria.size() + " critères de la grille.");
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> e : scores.entrySet()) {
            BigDecimal v = e.getValue();
            if (v == null || v.signum() < 0 || v.compareTo(BigDecimal.valueOf(max)) > 0 || v.scale() > 2) {
                throw BusinessException.invalidField("scores." + e.getKey(), "Note attendue entre 0 et " + max + ".");
            }
            sum = sum.add(v);
        }
        BigDecimal average = sum.divide(BigDecimal.valueOf(criteria.size()), 2, RoundingMode.HALF_UP);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        try {
            jdbc.update(con -> {
                var ps = con.prepareStatement("""
                        INSERT INTO tutor_evaluation (agreement_id, tutor_account_id, average, comment, submitted_at)
                        VALUES (?, ?, ?, ?, ?)""", new String[] {"id"});
                ps.setLong(1, agreementId);
                ps.setLong(2, actor.id());
                ps.setBigDecimal(3, average);
                ps.setString(4, comment == null || comment.isBlank() ? null : comment.trim());
                ps.setObject(5, Sql.utc(time.now()));
                return ps;
            }, key);
        } catch (DuplicateKeyException e) {
            throw BusinessException.conflict("EVALUATION_EXISTS", "Ce stage a déjà été évalué par le tuteur.");
        }
        long evaluationId = key.getKey().longValue();
        scores.forEach((criterion, value) -> jdbc.update(
                "INSERT INTO criterion_score (evaluation_id, criterion_id, score) VALUES (?, ?, ?)",
                evaluationId, criterion, value));
        audit.record(actor, "EVALUATION_TUTEUR", "CONVENTION", agreementId, g.getYearId(), g.getProgramId(), null,
                "Moyenne " + average);
        notifications.notify(g.getStudentId(), "evaluation:" + agreementId, "Évaluation du tuteur",
                "Votre tuteur a saisi son évaluation de fin de stage.", "/dossiers/" + agreementId);
        notifications.notifyAll(notifications.coordinatorsOf(g.getProgramId()), "evaluation:" + agreementId,
                "Évaluation du tuteur saisie", "Évaluation de " + name(g.getStudentId()) + " : " + average + "/" + max + ".",
                "/dossiers/" + agreementId);
        return average;
    }

    /** RG33 : alerte de retard de rapport à l'étudiant et à l'encadrant, une fois par échéance (tâche planifiée). */
    @Transactional
    public int lateReportReminders() {
        LocalDate today = time.today();
        int sent = 0;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT g.id, g.year_id, g.start_date, g.end_date, g.student_id,
                       (SELECT MAX(r.submitted_at) FROM progress_report r WHERE r.agreement_id = g.id AND r.kind = 'AVANCEMENT') AS last_report
                FROM agreement g JOIN academic_year y ON y.id = g.year_id AND y.status = 'ACTIVE'
                WHERE g.status = 'SIGNEE' AND g.start_date <= ? AND g.end_date >= ?""", today, today);
        for (Map<String, Object> r : rows) {
            long id = ((Number) r.get("id")).longValue();
            int interval = parameters.rules(((Number) r.get("year_id")).longValue()).get(RuleKey.REPORT_INTERVAL_DAYS);
            LocalDate start = ((java.sql.Date) r.get("start_date")).toLocalDate();
            Object last = r.get("last_report");
            LocalDate reference = last == null ? start
                    : time.dateOf(((java.time.LocalDateTime) last).toInstant(java.time.ZoneOffset.UTC));
            LocalDate due = reference.plusDays(interval);
            if (!today.isAfter(due)) {
                continue;
            }
            // Revérification sous verrou partagé : un dépôt, une annulation ou un archivage survenu depuis la
            // lecture initiale (pendant l'exécution de la tâche) annule le rappel.
            Map<String, Object> fresh = jdbc.queryForMap("""
                    SELECT g.status, y.status AS year_status FROM agreement g JOIN academic_year y ON y.id = g.year_id
                    WHERE g.id = ? FOR SHARE""", id);
            Object lastNow = jdbc.queryForObject("SELECT MAX(submitted_at) FROM progress_report WHERE agreement_id = ? "
                    + "AND kind = 'AVANCEMENT'", Object.class, id);
            if (!"SIGNEE".equals(fresh.get("status")) || !"ACTIVE".equals(fresh.get("year_status"))
                    || !java.util.Objects.equals(String.valueOf(lastNow), String.valueOf(last))) {
                continue;
            }
            long student = ((Number) r.get("student_id")).longValue();
            String key = "report-late:" + id + ":" + due;
            if (notifications.notify(student, key, "Rapport d'avancement en retard",
                    "Aucun rapport depuis le " + reference + " : un dépôt était attendu au plus tard le " + due + ".",
                    "/dossiers/" + id)) {
                sent++;
            }
            for (Long teacher : jdbc.queryForList("SELECT teacher_id FROM supervision WHERE agreement_id = ? AND ended_at IS NULL",
                    Long.class, id)) {
                notifications.notify(teacher, key, "Rapport en retard",
                        name(student) + " n'a pas déposé de rapport depuis le " + reference + ".", "/enseignant/encadrements");
            }
        }
        return sent;
    }

    private long insertReport(long agreementId, String kind, String title, long documentId) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        Instant now = time.now();
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO progress_report (agreement_id, kind, title, document_id, submitted_at) VALUES (?, ?, ?, ?, ?)""",
                    new String[] {"id"});
            ps.setLong(1, agreementId);
            ps.setString(2, kind);
            ps.setString(3, title);
            ps.setLong(4, documentId);
            ps.setObject(5, Sql.utc(now));
            return ps;
        }, key);
        return key.getKey().longValue();
    }

    private void notifyFollowers(Agreement g, String key, String title, String body) {
        java.util.Set<Long> to = new java.util.LinkedHashSet<>(jdbc.queryForList(
                "SELECT teacher_id FROM supervision WHERE agreement_id = ? AND ended_at IS NULL", Long.class, g.getId()));
        if (g.getTutorAccountId() != null) {
            to.add(g.getTutorAccountId());
        }
        notifications.notifyAll(to, key, title, body, "/dossiers/" + g.getId());
    }

    private String name(long accountId) {
        return jdbc.queryForObject("SELECT full_name FROM account WHERE id = ?", String.class, accountId);
    }
}
