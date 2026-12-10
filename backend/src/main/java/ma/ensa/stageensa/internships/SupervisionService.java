package ma.ensa.stageensa.internships;

import java.time.Instant;
import java.util.Optional;
import ma.ensa.stageensa.accounts.TeacherRepository;
import ma.ensa.stageensa.agreements.Agreement;
import ma.ensa.stageensa.agreements.AgreementAccess;
import ma.ensa.stageensa.agreements.AgreementRepository;
import ma.ensa.stageensa.agreements.AgreementStatus;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.notify.NotificationService;
import ma.ensa.stageensa.shared.params.ParameterService;
import ma.ensa.stageensa.shared.params.RuleKey;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** F5.1, RG31, RG32 : affectation de l'encadrant sous verrou enseignant, en tenant compte de la charge. */
@Service
public class SupervisionService {

    private final SupervisionRepository supervisions;
    private final AgreementRepository agreements;
    private final TeacherRepository teachers;
    private final AgreementAccess access;
    private final YearService years;
    private final ParameterService parameters;
    private final AuditService audit;
    private final NotificationService notifications;
    private final SchoolTime time;
    private final JdbcTemplate jdbc;

    public SupervisionService(SupervisionRepository supervisions, AgreementRepository agreements,
                              TeacherRepository teachers, AgreementAccess access, YearService years,
                              ParameterService parameters, AuditService audit, NotificationService notifications,
                              SchoolTime time, JdbcTemplate jdbc) {
        this.supervisions = supervisions;
        this.agreements = agreements;
        this.teachers = teachers;
        this.access = access;
        this.years = years;
        this.parameters = parameters;
        this.audit = audit;
        this.notifications = notifications;
        this.time = time;
        this.jdbc = jdbc;
    }

    @Transactional
    public void assign(Actor actor, long agreementId, long teacherId) {
        access.require(actor, agreementId, AgreementAccess.Relation.COORDINATOR);
        years.lockForMutation(jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, agreementId));
        Agreement agreement = agreements.lockById(agreementId).orElseThrow();
        if (agreement.getStatus() == AgreementStatus.ANNULEE) {
            throw BusinessException.conflict("INVALID_TRANSITION", "Cette convention est annulée.");
        }
        Boolean active = jdbc.query("SELECT a.active FROM teacher t JOIN account a ON a.id = t.account_id WHERE t.account_id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : null, teacherId);
        if (active == null) {
            throw BusinessException.invalidField("teacherId", "Enseignant inconnu.");
        }
        if (!active) {
            throw BusinessException.conflict("TEACHER_INACTIVE", "Ce compte enseignant est désactivé.");
        }
        Optional<Supervision> current = supervisions.findCurrent(agreementId);
        if (current.isPresent() && current.get().getTeacherId() == teacherId) {
            return;
        }
        teachers.lockById(teacherId);
        int max = parameters.rules(agreement.getYearId()).get(RuleKey.MAX_SUPERVISED);
        Long load = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT g.student_id) FROM supervision s JOIN agreement g ON g.id = s.agreement_id
                WHERE s.teacher_id = ? AND s.year_id = ? AND s.ended_at IS NULL AND g.status <> 'ANNULEE'
                  AND g.student_id <> ?""", Long.class, teacherId, agreement.getYearId(), agreement.getStudentId());
        if (load != null && load >= max) {
            throw BusinessException.conflict("SUPERVISION_LIMIT",
                    "Cet enseignant encadre déjà " + load + " étudiants cette année (maximum " + max + ").");
        }
        Instant now = time.now();
        current.ifPresent(s -> {
            s.end(now);
            supervisions.saveAndFlush(s);
        });
        supervisions.saveAndFlush(new Supervision(agreementId, teacherId, agreement.getYearId(), actor.id(), now));
        String teacherName = jdbc.queryForObject("SELECT full_name FROM account WHERE id = ?", String.class, teacherId);
        audit.record(actor, current.isPresent() ? "ENCADRANT_REAFFECTE" : "ENCADRANT_AFFECTE", "CONVENTION",
                agreementId, agreement.getYearId(), agreement.getProgramId(), null, teacherName);
        String studentName = jdbc.queryForObject("SELECT full_name FROM account WHERE id = ?", String.class,
                agreement.getStudentId());
        notifications.notify(teacherId, "supervision:" + agreementId + ":teacher:" + teacherId, "Nouvel encadrement",
                "Vous encadrez désormais " + studentName + " (" + agreement.getSubject() + ").", "/enseignant/encadrements");
        notifications.notify(agreement.getStudentId(), "supervision:" + agreementId + ":student:" + teacherId,
                "Encadrant affecté", teacherName + " est votre encadrant pédagogique.", "/etudiant/suivi");
    }
}
