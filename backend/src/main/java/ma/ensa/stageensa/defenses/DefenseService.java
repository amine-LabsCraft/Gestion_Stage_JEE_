package ma.ensa.stageensa.defenses;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import ma.ensa.stageensa.accounts.Scopes;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.pdf.PdfService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Module 6 : jury (RG39), planification sans chevauchement (RG40), notes, PV et rectifications (RG41 à RG43).
 * Ordre de verrouillage : année (partagé), soutenance, salles par ID croissant, enseignants par ID croissant.
 */
@Service
public class DefenseService {

    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("H 'h' mm");

    private final JdbcTemplate jdbc;
    private final YearService years;
    private final ParameterService parameters;
    private final Scopes scopes;
    private final NotificationService notifications;
    private final AuditService audit;
    private final DocumentService documents;
    private final PdfService pdf;
    private final SchoolTime time;

    public DefenseService(JdbcTemplate jdbc, YearService years, ParameterService parameters, Scopes scopes,
                          NotificationService notifications, AuditService audit, DocumentService documents,
                          PdfService pdf, SchoolTime time) {
        this.jdbc = jdbc;
        this.years = years;
        this.parameters = parameters;
        this.scopes = scopes;
        this.notifications = notifications;
        this.audit = audit;
        this.documents = documents;
        this.pdf = pdf;
        this.time = time;
    }

    /** Ligne de soutenance avec les données du dossier utiles aux contrôles. */
    public record DefenseRow(long id, long agreementId, long yearId, long programId, String status, Long roomId,
                             Instant startsAt, Instant endsAt, long studentId) {
    }

    public record GradeLine(long teacherId, String teacher, String role, BigDecimal grade) {
    }

    public record MinutesView(Long minutesId, Integer version, boolean validated, int expectedGrades, int enteredGrades,
                              boolean tutorEvaluated, BigDecimal juryAverage, BigDecimal tutorGrade, int juryWeight,
                              int tutorWeight, BigDecimal finalGrade, String mention, Boolean admitted, Long documentId,
                              List<GradeLine> grades) {
    }

    // ------------------------------------------------------------------ jury

    /** F6.2, RG37, RG39 : PFE signé, trois enseignants distincts dont l'encadrant courant. */
    @Transactional
    public long constituteJury(Actor actor, long agreementId, List<Long> teacherIds, long presidentId) {
        actor.require(Role.COORDINATEUR);
        Map<String, Object> g = jdbc.query(
                "SELECT year_id, program_id, offer_type, student_id FROM agreement WHERE id = ?",
                rs -> rs.next() ? Map.<String, Object>of("year", rs.getLong(1), "program", rs.getLong(2),
                        "type", rs.getString(3), "student", rs.getLong(4)) : null, agreementId);
        if (g == null || !scopes.coordinatorPrograms(actor.id()).contains((Long) g.get("program"))) {
            throw BusinessException.notFound("Dossier de stage");
        }
        long yearId = (Long) g.get("year");
        long programId = (Long) g.get("program");
        long studentId = (Long) g.get("student");
        years.lockForMutation(yearId);
        String status = jdbc.queryForObject("SELECT status FROM agreement WHERE id = ? FOR UPDATE", String.class, agreementId);
        if (!"PFE".equals(g.get("type"))) {
            throw BusinessException.conflict("DEFENSE_PFE_ONLY",
                    "Seuls les PFE donnent lieu à une soutenance ; les autres stages sont validés par le tuteur (RG37).");
        }
        if (!"SIGNEE".equals(status)) {
            throw BusinessException.conflict("AGREEMENT_NOT_SIGNED", "La convention doit être signée.");
        }
        int size = parameters.rules(yearId).get(RuleKey.JURY_SIZE);
        TreeSet<Long> distinct = new TreeSet<>(teacherIds == null ? List.of() : teacherIds);
        if (teacherIds == null || distinct.size() != teacherIds.size() || distinct.size() != size) {
            throw BusinessException.invalidField("teacherIds", "Le jury comprend exactement " + size
                    + " enseignants distincts (RG39).");
        }
        Long supervisor = jdbc.query("SELECT teacher_id FROM supervision WHERE agreement_id = ? AND ended_at IS NULL",
                rs -> rs.next() ? rs.getLong(1) : null, agreementId);
        if (supervisor == null) {
            throw BusinessException.conflict("SUPERVISOR_REQUIRED", "Affectez d'abord un encadrant.");
        }
        if (!distinct.contains(supervisor)) {
            throw BusinessException.invalidField("teacherIds", "L'encadrant de l'étudiant fait partie du jury (RG39).");
        }
        if (!distinct.contains(presidentId) || presidentId == supervisor) {
            throw BusinessException.invalidField("presidentId",
                    "Le président est un membre du jury autre que l'encadrant.");
        }
        long active = count("SELECT COUNT(*) FROM teacher t JOIN account a ON a.id = t.account_id WHERE a.active = 1 "
                + "AND t.account_id IN (" + Sql.placeholders(distinct) + ")", distinct.toArray());
        if (active != size) {
            throw BusinessException.invalidField("teacherIds", "Chaque juré doit être un enseignant actif.");
        }

        DefenseRow existing = lockByAgreement(agreementId);
        Instant now = time.now();
        long defenseId;
        List<Long> previous = List.of();
        if (existing == null) {
            GeneratedKeyHolder key = new GeneratedKeyHolder();
            try {
                jdbc.update(con -> {
                    var ps = con.prepareStatement("""
                            INSERT INTO defense (agreement_id, year_id, program_id, status, created_at, updated_at)
                            VALUES (?, ?, ?, 'JURY_CONSTITUE', ?, ?)""", new String[] {"id"});
                    ps.setLong(1, agreementId);
                    ps.setLong(2, yearId);
                    ps.setLong(3, programId);
                    ps.setObject(4, Sql.utc(now));
                    ps.setObject(5, Sql.utc(now));
                    return ps;
                }, key);
            } catch (DuplicateKeyException e) {
                throw BusinessException.conflict("DEFENSE_EXISTS", "Un jury existe déjà pour ce dossier ; rechargez.");
            }
            defenseId = key.getKey().longValue();
        } else {
            defenseId = existing.id();
            if ("PV_VALIDE".equals(existing.status())) {
                throw BusinessException.conflict("MINUTES_LOCKED", "Le procès-verbal est validé : le jury est figé.");
            }
            if (count("SELECT COUNT(*) FROM jury_grade WHERE defense_id = ?", defenseId) > 0) {
                throw BusinessException.conflict("GRADES_ENTERED", "Des notes sont saisies : le jury ne peut plus changer.");
            }
            previous = jdbc.queryForList("SELECT teacher_id FROM jury_member WHERE defense_id = ?", Long.class, defenseId);
            if ("PLANIFIEE".equals(existing.status())) {
                TreeSet<Long> union = new TreeSet<>(previous);
                union.addAll(distinct);
                lockRooms(new TreeSet<>(List.of(existing.roomId())));
                lockTeachers(union);
                requireFree(defenseId, null, existing.startsAt(), existing.endsAt(), distinct);
            }
            jdbc.update("DELETE FROM jury_member WHERE defense_id = ?", defenseId);
        }
        for (Long t : distinct) {
            String role = t.equals(supervisor) ? "ENCADRANT" : t == presidentId ? "PRESIDENT" : "MEMBRE";
            jdbc.update("INSERT INTO jury_member (defense_id, teacher_id, jury_role) VALUES (?, ?, ?)", defenseId, t, role);
        }
        if (existing != null && "PLANIFIEE".equals(existing.status())) {
            replaceTeacherBookings(defenseId, existing.startsAt(), existing.endsAt(), distinct);
        }
        jdbc.update("UPDATE defense SET updated_at = ? WHERE id = ?", Sql.utc(now), defenseId);
        audit.record(actor, existing == null ? "JURY_CONSTITUE" : "JURY_MODIFIE", "SOUTENANCE", defenseId, yearId,
                programId, null, "Jurés " + distinct + ", président " + presidentId);
        for (Long t : distinct) {
            if (!previous.contains(t)) {
                notifications.notify(t, "jury:" + defenseId + ":" + t + ":" + now.toEpochMilli(), "Désignation dans un jury",
                        "Vous êtes membre du jury de " + name(studentId) + ".", "/enseignant/jurys");
            }
        }
        return defenseId;
    }

    // ------------------------------------------------------------ planning

    /** F6.3, RG38, RG40 : créneau de durée paramétrée, salle et jurés libres, après la fin et le rapport final. */
    @Transactional
    public void schedule(Actor actor, long defenseId, long roomId, Instant startsAt) {
        DefenseRow d = coordinatorLock(actor, defenseId);
        if ("PV_VALIDE".equals(d.status())) {
            throw BusinessException.conflict("MINUTES_LOCKED", "Le procès-verbal est validé.");
        }
        // Rejeu exact (double clic, réponse perdue) : la soutenance est déjà à cet endroit, rien ne change.
        if ("PLANIFIEE".equals(d.status()) && d.roomId() != null && d.roomId() == roomId && startsAt != null
                && startsAt.equals(d.startsAt())) {
            return;
        }
        if (count("SELECT COUNT(*) FROM jury_grade WHERE defense_id = ?", defenseId) > 0) {
            throw BusinessException.conflict("GRADES_ENTERED",
                    "Des notes sont saisies : la soutenance ne peut plus être déplacée.");
        }
        if (startsAt == null) {
            throw BusinessException.invalidField("startsAt", "Date et heure obligatoires.");
        }
        if (!startsAt.isAfter(time.now())) {
            throw BusinessException.invalidField("startsAt", "Le créneau doit être dans le futur.");
        }
        var end = jdbc.queryForObject("SELECT end_date FROM agreement WHERE id = ?", java.sql.Date.class, d.agreementId())
                .toLocalDate();
        if (!time.dateOf(startsAt).isAfter(end)) {
            throw BusinessException.invalidField("startsAt",
                    "La soutenance a lieu après la fin du stage (" + end + ", RG38).");
        }
        // Même définition que l'état de préparation affiché dans la liste (DefenseReadiness).
        var missing = DefenseReadiness.missing(true,
                count("SELECT COUNT(*) FROM supervision WHERE agreement_id = ? AND ended_at IS NULL", d.agreementId()) > 0,
                count("SELECT COUNT(*) FROM progress_report WHERE agreement_id = ? AND kind = 'FINAL'", d.agreementId()) > 0);
        if (missing.contains(DefenseReadiness.Missing.ENCADRANT)) {
            throw BusinessException.conflict("SUPERVISOR_REQUIRED", "Affectez d'abord un encadrant.");
        }
        if (missing.contains(DefenseReadiness.Missing.RAPPORT_FINAL)) {
            throw BusinessException.conflict("FINAL_REPORT_REQUIRED",
                    "Le rapport final doit être déposé avant la programmation (RG38).");
        }
        if (count("SELECT COUNT(*) FROM room WHERE id = ? AND active = 1", roomId) == 0) {
            throw BusinessException.invalidField("roomId", "Salle inconnue ou inactive.");
        }
        int minutes = parameters.rules(d.yearId()).get(RuleKey.SLOT_MINUTES);
        Instant endsAt = startsAt.plus(Duration.ofMinutes(minutes));
        TreeSet<Long> rooms = new TreeSet<>();
        rooms.add(roomId);
        if (d.roomId() != null) {
            rooms.add(d.roomId());
        }
        TreeSet<Long> teachers = new TreeSet<>(jdbc.queryForList(
                "SELECT teacher_id FROM jury_member WHERE defense_id = ?", Long.class, defenseId));
        lockRooms(rooms);
        lockTeachers(teachers);
        requireFree(defenseId, roomId, startsAt, endsAt, teachers);

        jdbc.update("DELETE FROM room_booking WHERE defense_id = ?", defenseId);
        jdbc.update("INSERT INTO room_booking (defense_id, room_id, starts_at, ends_at) VALUES (?, ?, ?, ?)", defenseId,
                roomId, Sql.utc(startsAt), Sql.utc(endsAt));
        replaceTeacherBookings(defenseId, startsAt, endsAt, teachers);
        jdbc.update("""
                UPDATE defense SET status = 'PLANIFIEE', room_id = ?, starts_at = ?, ends_at = ?, updated_at = ? WHERE id = ?""",
                roomId, Sql.utc(startsAt), Sql.utc(endsAt), Sql.utc(time.now()), defenseId);
        String room = jdbc.queryForObject("SELECT CONCAT(CONVERT(code USING utf8mb4), ' – ', label) FROM room WHERE id = ?", String.class, roomId);
        String when = HUMAN.format(time.local(startsAt));
        // RG44, F6.4 : chaque planification effective porte une révision tirée du journal persisté ;
        // un changement de salle à heure fixe, ou un retour A → B → A, produit donc un nouveau message.
        long revision = 1 + count("""
                SELECT COUNT(*) FROM audit_event WHERE entity_type = 'SOUTENANCE' AND entity_id = ?
                AND action IN ('SOUTENANCE_PLANIFIEE', 'SOUTENANCE_REPLANIFIEE')""", defenseId);
        boolean moved = d.startsAt() != null;
        audit.record(actor, moved ? "SOUTENANCE_REPLANIFIEE" : "SOUTENANCE_PLANIFIEE", "SOUTENANCE",
                defenseId, d.yearId(), d.programId(), null, when + ", salle " + room);
        String key = "defense:" + defenseId + ":slot:" + startsAt.toEpochMilli() + ":v" + revision;
        String title = moved ? "Soutenance modifiée" : "Soutenance programmée";
        String body = "Soutenance de " + name(d.studentId()) + " le " + when + ", salle " + room + "."
                + (moved ? " Ces informations remplacent la convocation précédente." : "");
        notifications.notify(d.studentId(), key, title, body, "/soutenances/" + defenseId);
        notifications.notifyAll(teachers, key, title, body, "/enseignant/jurys");
    }

    /** RG40 : indisponibilité déclarée par l'enseignant, refusée si elle chevauche une réservation. */
    @Transactional
    public long declareUnavailability(Actor actor, Instant startsAt, Instant endsAt, String reason) {
        actor.require(Role.ENSEIGNANT);
        years.lockForMutation(years.current().id());
        if (startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)) {
            throw BusinessException.invalidField("endsAt", "La fin doit suivre le début.");
        }
        if (reason != null && reason.length() > 200) {
            throw BusinessException.invalidField("reason", "200 caractères au plus.");
        }
        lockTeachers(new TreeSet<>(List.of(actor.id())));
        long clash = count("SELECT COUNT(*) FROM teacher_booking WHERE teacher_id = ? AND starts_at < ? AND ends_at > ?",
                actor.id(), Sql.utc(endsAt), Sql.utc(startsAt));
        if (clash > 0) {
            throw BusinessException.conflict("DEFENSE_BOOKING_CONFLICT",
                    "Cette période chevauche une soutenance ou une indisponibilité déjà déclarée.");
        }
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO teacher_booking (defense_id, teacher_id, starts_at, ends_at, reason) VALUES (NULL, ?, ?, ?, ?)""",
                    new String[] {"id"});
            ps.setLong(1, actor.id());
            ps.setObject(2, Sql.utc(startsAt));
            ps.setObject(3, Sql.utc(endsAt));
            ps.setString(4, reason == null || reason.isBlank() ? null : reason.trim());
            return ps;
        }, key);
        return key.getKey().longValue();
    }

    @Transactional
    public void removeUnavailability(Actor actor, long id) {
        actor.require(Role.ENSEIGNANT);
        years.lockForMutation(years.current().id());
        lockTeachers(new TreeSet<>(List.of(actor.id())));
        int n = jdbc.update("DELETE FROM teacher_booking WHERE id = ? AND teacher_id = ? AND defense_id IS NULL", id,
                actor.id());
        if (n == 0) {
            throw BusinessException.notFound("Indisponibilité");
        }
    }

    // --------------------------------------------------------------- notes

    /** F6.5 : chaque juré saisit sa note à partir de l'heure de soutenance ; verrouillée après le PV (RG43). */
    @Transactional
    public void enterGrade(Actor actor, long defenseId, BigDecimal grade) {
        actor.require(Role.ENSEIGNANT);
        DefenseRow d = juryLock(actor, defenseId);
        if ("PV_VALIDE".equals(d.status())) {
            throw BusinessException.conflict("GRADES_LOCKED",
                    "Le procès-verbal est validé : demandez une rectification motivée (RG43).");
        }
        if (!"PLANIFIEE".equals(d.status()) || d.startsAt() == null || time.now().isBefore(d.startsAt())) {
            throw BusinessException.conflict("DEFENSE_NOT_HELD", "La note se saisit à partir de l'heure de soutenance.");
        }
        validGrade(d.yearId(), grade, "grade");
        Instant now = time.now();
        jdbc.update("""
                INSERT INTO jury_grade (defense_id, teacher_id, grade, entered_at, updated_at) VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE grade = VALUES(grade), updated_at = VALUES(updated_at)""",
                defenseId, actor.id(), grade, Sql.utc(now), Sql.utc(now));
    }

    /** Aperçu du calcul ou dernière version validée du PV. */
    @Transactional(readOnly = true)
    public MinutesView minutes(DefenseRow d) {
        List<GradeLine> lines = gradeLines(d.id());
        int expected = lines.size();
        int entered = (int) lines.stream().filter(l -> l.grade() != null).count();
        BigDecimal tutor = tutorExact(d.agreementId());
        var rules = parameters.rules(d.yearId());
        Map<String, Object> last = latestMinutes(d.id());
        if (last != null) {
            return new MinutesView(((Number) last.get("id")).longValue(), ((Number) last.get("version_no")).intValue(),
                    true, expected, entered, true, (BigDecimal) last.get("jury_average"),
                    (BigDecimal) last.get("tutor_grade"), ((BigDecimal) last.get("jury_weight")).intValue(),
                    ((BigDecimal) last.get("tutor_weight")).intValue(), (BigDecimal) last.get("final_grade"),
                    (String) last.get("mention"), truthy(last.get("admitted")),
                    ((Number) last.get("document_id")).longValue(), lines);
        }
        int jw = rules.get(RuleKey.JURY_WEIGHT);
        int tw = rules.get(RuleKey.TUTOR_WEIGHT);
        if (entered < expected || expected == 0 || tutor == null) {
            return new MinutesView(null, null, false, expected, entered, tutor != null, null,
                    tutor == null ? null : tutor.setScale(2, RoundingMode.HALF_UP), jw, tw, null, null, null, null, lines);
        }
        var r = GradeCalculator.pfe(lines.stream().map(GradeLine::grade).toList(), tutor, jw, tw, thresholds(d.yearId()));
        return new MinutesView(null, null, false, expected, entered, true, r.juryAverage(), r.tutorGrade(), jw, tw,
                r.finalRounded(), r.mention().name(), r.admitted(), null, lines);
    }

    /** RG41 à RG43 : validation du PV par le coordinateur, impossible avec une note manquante. */
    @Transactional
    public long validateMinutes(Actor actor, long defenseId) {
        DefenseRow d = coordinatorLock(actor, defenseId);
        if ("PV_VALIDE".equals(d.status())) {
            throw BusinessException.conflict("MINUTES_LOCKED", "Le procès-verbal est déjà validé.");
        }
        if (!"PLANIFIEE".equals(d.status()) || time.now().isBefore(d.startsAt())) {
            throw BusinessException.conflict("DEFENSE_NOT_HELD", "La soutenance n'a pas encore eu lieu.");
        }
        List<GradeLine> lines = gradeLines(defenseId);
        if (lines.isEmpty() || lines.stream().anyMatch(l -> l.grade() == null)) {
            throw BusinessException.conflict("GRADES_MISSING", "Toutes les notes du jury sont requises.");
        }
        if (tutorExact(d.agreementId()) == null) {
            throw BusinessException.conflict("TUTOR_EVALUATION_MISSING", "L'évaluation du tuteur est requise (RG41).");
        }
        long id = writeMinutes(actor, d, lines, null);
        jdbc.update("UPDATE defense SET status = 'PV_VALIDE', updated_at = ? WHERE id = ?", Sql.utc(time.now()), defenseId);
        audit.record(actor, "PV_VALIDE", "SOUTENANCE", defenseId, d.yearId(), d.programId(), null, "Version 1");
        String key = "minutes:" + defenseId + ":v1";
        notifications.notify(d.studentId(), key, "Résultat de soutenance",
                "Votre procès-verbal de soutenance est disponible.", "/soutenances/" + defenseId);
        notifications.notifyAll(lines.stream().map(GradeLine::teacherId).toList(), key, "PV validé",
                "Le procès-verbal de " + name(d.studentId()) + " est validé.", "/enseignant/jurys");
        return id;
    }

    /** RG43 : demande de rectification motivée par un juré après verrouillage. */
    @Transactional
    public long requestGradeAmendment(Actor actor, long defenseId, BigDecimal newGrade, String reason) {
        actor.require(Role.ENSEIGNANT);
        DefenseRow d = juryLock(actor, defenseId);
        if (!"PV_VALIDE".equals(d.status())) {
            throw BusinessException.conflict("MINUTES_NOT_VALIDATED",
                    "Avant validation du PV, modifiez directement la note.");
        }
        if (reason == null || reason.isBlank() || reason.length() > 1000) {
            throw BusinessException.invalidField("reason", "Le motif est obligatoire (RG43).");
        }
        validGrade(d.yearId(), newGrade, "newGrade");
        if (count("SELECT COUNT(*) FROM grade_amendment WHERE defense_id = ? AND teacher_id = ? AND status = 'DEMANDE'",
                defenseId, actor.id()) > 0) {
            throw BusinessException.conflict("AMENDMENT_PENDING", "Une demande est déjà en attente de décision.");
        }
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        Instant now = time.now();
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO grade_amendment (defense_id, teacher_id, new_grade, reason, status, requested_by, requested_at)
                    VALUES (?, ?, ?, ?, 'DEMANDE', ?, ?)""", new String[] {"id"});
            ps.setLong(1, defenseId);
            ps.setLong(2, actor.id());
            ps.setBigDecimal(3, newGrade);
            ps.setString(4, reason.trim());
            ps.setLong(5, actor.id());
            ps.setObject(6, Sql.utc(now));
            return ps;
        }, key);
        long id = key.getKey().longValue();
        audit.record(actor, "RECTIFICATION_DEMANDEE", "SOUTENANCE", defenseId, d.yearId(), d.programId(), reason.trim(),
                "Nouvelle note " + newGrade);
        notifications.notifyAll(notifications.coordinatorsOf(d.programId()), "grade-amendment:" + id,
                "Demande de rectification de note", actor.name() + " demande une rectification sur le PV de "
                        + name(d.studentId()) + ".", "/coordination/soutenances");
        return id;
    }

    /** RG43, RG45 : décision motivée ; l'approbation crée une nouvelle version auditée du PV. */
    @Transactional
    public void decideGradeAmendment(Actor actor, long defenseId, long amendmentId, boolean approve, String reason) {
        DefenseRow d = coordinatorLock(actor, defenseId);
        Map<String, Object> a = jdbc.query("""
                SELECT teacher_id, new_grade, status, reason FROM grade_amendment WHERE id = ? AND defense_id = ? FOR UPDATE""",
                rs -> rs.next() ? Map.<String, Object>of("teacher", rs.getLong(1), "grade", rs.getBigDecimal(2),
                        "status", rs.getString(3), "reason", rs.getString(4)) : null, amendmentId, defenseId);
        if (a == null) {
            throw BusinessException.notFound("Demande de rectification");
        }
        if (!"DEMANDE".equals(a.get("status"))) {
            throw BusinessException.conflict("AMENDMENT_DECIDED", "Cette demande a déjà été traitée.");
        }
        if (!approve && (reason == null || reason.isBlank())) {
            throw BusinessException.invalidField("reason", "Le motif du refus est obligatoire.");
        }
        Instant now = time.now();
        String decision = reason == null || reason.isBlank() ? null : reason.trim();
        jdbc.update("""
                UPDATE grade_amendment SET status = ?, decided_by = ?, decided_at = ?, decision_reason = ? WHERE id = ?""",
                approve ? "APPROUVEE" : "REFUSEE", actor.id(), Sql.utc(now), decision, amendmentId);
        long teacher = (Long) a.get("teacher");
        if (approve) {
            jdbc.update("UPDATE jury_grade SET grade = ?, updated_at = ? WHERE defense_id = ? AND teacher_id = ?",
                    a.get("grade"), Sql.utc(now), defenseId, teacher);
            writeMinutes(actor, d, gradeLines(defenseId), amendmentId);
            notifications.notify(d.studentId(), "minutes:" + defenseId + ":amendment:" + amendmentId, "PV rectifié",
                    "Une nouvelle version de votre procès-verbal est disponible.", "/soutenances/" + defenseId);
        }
        audit.record(actor, approve ? "RECTIFICATION_APPROUVEE" : "RECTIFICATION_REFUSEE", "SOUTENANCE", defenseId,
                d.yearId(), d.programId(), approve ? (String) a.get("reason") : decision,
                "Juré " + teacher + ", note " + a.get("grade"));
        notifications.notify(teacher, "grade-amendment:" + amendmentId + ":decision",
                approve ? "Rectification approuvée" : "Rectification refusée",
                approve ? "Votre rectification a été intégrée au PV." : "Motif : " + decision, "/enseignant/jurys");
    }

    // ---------------------------------------------------- accès (lecture)

    /** Soutenance visible : coordinateur de la filière, juré, ou étudiant titulaire ; sinon 404 (RG6). */
    public DefenseRow readable(Actor actor, long defenseId) {
        DefenseRow d = read(defenseId, false);
        if (d == null || !canRead(actor, d)) {
            throw BusinessException.notFound("Soutenance");
        }
        return d;
    }

    public boolean isJuror(Actor actor, long defenseId) {
        return actor.role() == Role.ENSEIGNANT
                && count("SELECT COUNT(*) FROM jury_member WHERE defense_id = ? AND teacher_id = ?", defenseId, actor.id()) > 0;
    }

    private boolean canRead(Actor actor, DefenseRow d) {
        return switch (actor.role()) {
            case COORDINATEUR -> scopes.coordinatorPrograms(actor.id()).contains(d.programId());
            case ENSEIGNANT -> isJuror(actor, d.id());
            case ETUDIANT -> d.studentId() == actor.id();
            default -> false;
        };
    }

    // ------------------------------------------------------------- interne

    private long writeMinutes(Actor actor, DefenseRow d, List<GradeLine> lines, Long amendmentId) {
        // D09, RG46 : le barème est figé quand le PV initial engage le dossier. Une rectification reprend les
        // coefficients et seuils en vigueur à la validation de la version 1 (historique versionné des paramètres) ;
        // une modification ultérieure des paramètres ne s'applique qu'aux nouveaux PV. Aucun ancien PV n'est recalculé.
        Map<String, Object> initial = jdbc.query(
                "SELECT validated_at, jury_weight, tutor_weight FROM minutes WHERE defense_id = ? AND version_no = 1",
                rs -> rs.next() ? Map.<String, Object>of("at", rs.getTimestamp(1).toInstant(), "jw", rs.getBigDecimal(2),
                        "tw", rs.getBigDecimal(3)) : null, d.id());
        Instant engaged = initial == null ? null : (Instant) initial.get("at");
        var rules = engaged == null ? parameters.rules(d.yearId()) : parameters.rulesAt(d.yearId(), engaged);
        // Coefficients : ceux enregistrés sur la version 1 ; seuils : historique des paramètres à cette date.
        int jw = initial == null ? rules.get(RuleKey.JURY_WEIGHT) : ((BigDecimal) initial.get("jw")).intValue();
        int tw = initial == null ? rules.get(RuleKey.TUTOR_WEIGHT) : ((BigDecimal) initial.get("tw")).intValue();
        BigDecimal tutor = tutorExact(d.agreementId());
        var r = GradeCalculator.pfe(lines.stream().map(GradeLine::grade).toList(), tutor, jw, tw, thresholds(rules));
        Integer last = jdbc.queryForObject("SELECT MAX(version_no) FROM minutes WHERE defense_id = ?", Integer.class, d.id());
        int version = last == null ? 1 : last + 1;
        Map<String, Object> info = jdbc.queryForMap("""
                SELECT a.full_name AS student, s.student_number, p.label AS program, g.reference, g.subject,
                       c.name AS company, r.code AS room
                FROM agreement g JOIN account a ON a.id = g.student_id JOIN student s ON s.account_id = g.student_id
                JOIN program p ON p.id = g.program_id JOIN company c ON c.id = g.company_id
                JOIN defense d ON d.agreement_id = g.id LEFT JOIN room r ON r.id = d.room_id
                WHERE g.id = ?""", d.agreementId());
        var held = time.local(d.startsAt());
        Map<String, String> head = new LinkedHashMap<>();
        head.put("Étudiant", String.valueOf(info.get("student")));
        head.put("Numéro d'étudiant", String.valueOf(info.get("student_number")));
        head.put("Filière", String.valueOf(info.get("program")));
        head.put("Convention", String.valueOf(info.get("reference")));
        head.put("Sujet", String.valueOf(info.get("subject")));
        head.put("Organisme d'accueil", String.valueOf(info.get("company")));
        head.put("Soutenance", PdfService.longDate(held.toLocalDate()) + " à " + held.format(HOUR)
                + (info.get("room") == null ? "" : ", salle " + info.get("room")));
        List<List<String>> jury = new ArrayList<>();
        String president = null;
        StringBuilder json = new StringBuilder("[");
        for (GradeLine l : lines) {
            jury.add(List.of(roleLabel(l.role()), l.teacher(), grade(l.grade())));
            if ("PRESIDENT".equals(l.role())) {
                president = l.teacher();
            }
            if (json.length() > 1) {
                json.append(',');
            }
            json.append("{\"teacherId\":").append(l.teacherId()).append(",\"role\":\"").append(l.role())
                    .append("\",\"grade\":").append(l.grade().toPlainString()).append('}');
        }
        json.append(']');
        Map<String, String> calc = new LinkedHashMap<>();
        calc.put("Moyenne du jury", grade(r.juryAverage()) + " (coefficient " + jw + " %)");
        calc.put("Évaluation du tuteur", grade(r.tutorGrade()) + " (coefficient " + tw + " %)");
        calc.put("Règle appliquée", engaged == null
                ? "Coefficients et seuils en vigueur à la validation (RG46)"
                : "Coefficients et seuils du PV initial validé le " + PdfService.longDate(time.dateOf(engaged)) + " (RG46)");
        Map<String, String> result = new LinkedHashMap<>();
        result.put("Note finale", grade(r.finalRounded()));
        result.put("Mention", GradeCalculator.label(r.mention()));
        result.put("Décision", r.admitted() ? "Admis" : "Ajourné");
        List<PdfService.Block> blocks = new ArrayList<>(List.of(
                new PdfService.Fields("Dossier", head),
                new PdfService.Grid("Notes du jury", List.of("Qualité", "Membre du jury", "Note"),
                        new float[] {22, 56, 22}, jury),
                new PdfService.Fields("Calcul de la note", calc),
                new PdfService.Highlight("Résultat", result),
                new PdfService.Note("La note finale est égale à " + jw + " % de la moyenne du jury et " + tw
                        + " % de l'évaluation du tuteur. Le candidat est déclaré admis lorsque la note finale atteint "
                        + grade(thresholds(d.yearId()).pass()) + ".")));
        if (amendmentId != null) {
            String why = jdbc.queryForObject("SELECT reason FROM grade_amendment WHERE id = ?", String.class, amendmentId);
            blocks.add(new PdfService.Note("Version " + version + " établie après rectification motivée : " + why));
        }
        String reference = "PV-" + info.get("reference") + "-v" + version;
        String year = jdbc.queryForObject("SELECT label FROM academic_year WHERE id = ?", String.class, d.yearId());
        java.time.LocalDate issued = time.local(time.now()).toLocalDate();
        byte[] bytes = pdf.report(new PdfService.Report("Procès-verbal de soutenance",
                "Projet de fin d'études, filière " + info.get("program"),
                "Procès-verbal n°", reference,
                List.of("Année universitaire " + year, "Version " + version + " du " + PdfService.longDate(issued)),
                blocks, "Fait à Khouribga, le " + PdfService.longDate(issued) + ".",
                List.of(new PdfService.Signature("Le président du jury", president, "Date et signature"),
                        new PdfService.Signature("Le coordinateur de filière", actor.name(), "Date et signature"))));
        long doc = documents.storeGenerated("PROCES_VERBAL", reference + ".pdf", bytes, null);
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        Instant now = time.now();
        jdbc.update(con -> {
            var ps = con.prepareStatement("""
                    INSERT INTO minutes (defense_id, version_no, jury_average, tutor_grade, jury_weight, tutor_weight,
                      final_grade, mention, admitted, grades_json, validated_by, validated_at, document_id, amendment_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", new String[] {"id"});
            ps.setLong(1, d.id());
            ps.setInt(2, version);
            ps.setBigDecimal(3, r.juryAverage());
            ps.setBigDecimal(4, r.tutorGrade());
            ps.setBigDecimal(5, BigDecimal.valueOf(jw));
            ps.setBigDecimal(6, BigDecimal.valueOf(tw));
            ps.setBigDecimal(7, r.finalRounded());
            ps.setString(8, r.mention().name());
            ps.setBoolean(9, r.admitted());
            ps.setString(10, json.toString());
            ps.setLong(11, actor.id());
            ps.setObject(12, Sql.utc(now));
            ps.setLong(13, doc);
            if (amendmentId == null) {
                ps.setNull(14, java.sql.Types.BIGINT);
            } else {
                ps.setLong(14, amendmentId);
            }
            return ps;
        }, key);
        return key.getKey().longValue();
    }

    public GradeCalculator.Thresholds thresholds(long yearId) {
        return thresholds(parameters.rules(yearId));
    }

    private static GradeCalculator.Thresholds thresholds(ParameterService.Rules rules) {
        return new GradeCalculator.Thresholds(rules.decimal(RuleKey.PASS_THRESHOLD),
                rules.decimal(RuleKey.ASSEZ_BIEN_THRESHOLD), rules.decimal(RuleKey.BIEN_THRESHOLD),
                rules.decimal(RuleKey.TRES_BIEN_THRESHOLD));
    }

    /** Moyenne exacte des critères du tuteur (somme / nombre), sans arrondi intermédiaire. */
    public BigDecimal tutorExact(long agreementId) {
        return jdbc.query("""
                SELECT SUM(s.score), COUNT(*) FROM tutor_evaluation e JOIN criterion_score s ON s.evaluation_id = e.id
                WHERE e.agreement_id = ?""", rs -> {
            if (!rs.next() || rs.getLong(2) == 0) {
                return null;
            }
            return rs.getBigDecimal(1).divide(BigDecimal.valueOf(rs.getLong(2)), new MathContext(20));
        }, agreementId);
    }

    List<GradeLine> gradeLines(long defenseId) {
        return jdbc.query("""
                SELECT j.teacher_id, a.full_name, j.jury_role, g.grade FROM jury_member j JOIN account a ON a.id = j.teacher_id
                LEFT JOIN jury_grade g ON g.defense_id = j.defense_id AND g.teacher_id = j.teacher_id
                WHERE j.defense_id = ? ORDER BY FIELD(j.jury_role, 'PRESIDENT', 'ENCADRANT', 'MEMBRE'), j.teacher_id""",
                (rs, i) -> new GradeLine(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBigDecimal(4)), defenseId);
    }

    private Map<String, Object> latestMinutes(long defenseId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM minutes WHERE defense_id = ? ORDER BY version_no DESC LIMIT 1", defenseId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void validGrade(long yearId, BigDecimal grade, String field) {
        int max = parameters.rules(yearId).get(RuleKey.GRADE_MAX);
        if (grade == null || grade.signum() < 0 || grade.compareTo(BigDecimal.valueOf(max)) > 0
                || grade.stripTrailingZeros().scale() > 2) {
            throw BusinessException.invalidField(field, "Note attendue entre 0 et " + max + " (deux décimales au plus).");
        }
    }

    private DefenseRow coordinatorLock(Actor actor, long defenseId) {
        actor.require(Role.COORDINATEUR);
        DefenseRow peek = read(defenseId, false);
        if (peek == null || !scopes.coordinatorPrograms(actor.id()).contains(peek.programId())) {
            throw BusinessException.notFound("Soutenance");
        }
        years.lockForMutation(peek.yearId());
        // Ordre commun : année, convention, puis soutenance (la lecture verrouillée joint aussi la convention).
        // L'approbation d'un avenant et la réaffectation d'encadrant suivent le même ordre, sans montée de verrou.
        jdbc.queryForObject("SELECT id FROM agreement WHERE id = ? FOR UPDATE", Long.class, peek.agreementId());
        return read(defenseId, true);
    }

    private DefenseRow juryLock(Actor actor, long defenseId) {
        DefenseRow peek = read(defenseId, false);
        if (peek == null || !isJuror(actor, defenseId)) {
            throw BusinessException.notFound("Soutenance");
        }
        years.lockForMutation(peek.yearId());
        return read(defenseId, true);
    }

    private DefenseRow lockByAgreement(long agreementId) {
        Long id = jdbc.query("SELECT id FROM defense WHERE agreement_id = ?", rs -> rs.next() ? rs.getLong(1) : null,
                agreementId);
        return id == null ? null : read(id, true);
    }

    public DefenseRow read(long defenseId, boolean lock) {
        return jdbc.query("""
                SELECT d.id, d.agreement_id, d.year_id, d.program_id, d.status, d.room_id, d.starts_at, d.ends_at, g.student_id
                FROM defense d JOIN agreement g ON g.id = d.agreement_id WHERE d.id = ?""" + (lock ? " FOR UPDATE" : ""),
                rs -> rs.next() ? new DefenseRow(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
                        rs.getString(5), Sql.longOrNull(rs, "room_id"), Sql.instant(rs, "starts_at"),
                        Sql.instant(rs, "ends_at"), rs.getLong(9)) : null, defenseId);
    }

    private void lockRooms(TreeSet<Long> ids) {
        if (!ids.isEmpty()) {
            jdbc.queryForList("SELECT id FROM room WHERE id IN (" + Sql.placeholders(ids) + ") ORDER BY id FOR UPDATE",
                    Long.class, ids.toArray());
        }
    }

    private void lockTeachers(TreeSet<Long> ids) {
        if (!ids.isEmpty()) {
            jdbc.queryForList("SELECT account_id FROM teacher WHERE account_id IN (" + Sql.placeholders(ids)
                    + ") ORDER BY account_id FOR UPDATE", Long.class, ids.toArray());
        }
    }

    /** Chevauchements en intervalles demi-ouverts, hors réservations de la soutenance courante (RG40). */
    private void requireFree(long defenseId, Long roomId, Instant start, Instant end, Collection<Long> teachers) {
        List<String> conflicts = new ArrayList<>();
        if (roomId != null) {
            conflicts.addAll(jdbc.queryForList("""
                    SELECT CONCAT('SALLE#', b.room_id) FROM room_booking b
                    WHERE b.room_id = ? AND b.starts_at < ? AND b.ends_at > ? AND b.defense_id <> ?""",
                    String.class, roomId, Sql.utc(end), Sql.utc(start), defenseId));
        }
        if (!teachers.isEmpty()) {
            List<Object> args = new ArrayList<>(teachers);
            args.add(Sql.utc(end));
            args.add(Sql.utc(start));
            args.add(defenseId);
            conflicts.addAll(jdbc.queryForList(
                    "SELECT CONCAT(CASE WHEN b.defense_id IS NULL THEN 'INDISPONIBILITE#' ELSE 'JURE#' END, b.teacher_id) "
                            + "FROM teacher_booking b WHERE b.teacher_id IN (" + Sql.placeholders(teachers) + ") "
                            + "AND b.starts_at < ? AND b.ends_at > ? AND (b.defense_id IS NULL OR b.defense_id <> ?)",
                    String.class, args.toArray()));
        }
        if (!conflicts.isEmpty()) {
            throw BusinessException.conflict("DEFENSE_BOOKING_CONFLICT",
                    "Créneau indisponible : salle ou juré déjà réservé sur cette période (RG40).",
                    Map.of("conflicts", conflicts.stream().distinct().toList()));
        }
    }

    private void replaceTeacherBookings(long defenseId, Instant start, Instant end, Collection<Long> teachers) {
        jdbc.update("DELETE FROM teacher_booking WHERE defense_id = ?", defenseId);
        for (Long t : teachers) {
            jdbc.update("INSERT INTO teacher_booking (defense_id, teacher_id, starts_at, ends_at) VALUES (?, ?, ?, ?)",
                    defenseId, t, Sql.utc(start), Sql.utc(end));
        }
    }

    private static boolean truthy(Object o) {
        return o instanceof Boolean b ? b : o instanceof Number n && n.intValue() == 1;
    }

    /** Note sur 20 au format du procès-verbal : « 15,60 / 20 ». */
    private static String grade(BigDecimal value) {
        return PdfService.decimal(value.setScale(2, RoundingMode.HALF_UP)) + " / 20";
    }

    private static String roleLabel(String role) {
        return switch (role) {
            case "PRESIDENT" -> "Président";
            case "ENCADRANT" -> "Encadrant";
            default -> "Membre";
        };
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private String name(long accountId) {
        return jdbc.queryForObject("SELECT full_name FROM account WHERE id = ?", String.class, accountId);
    }
}
