package ma.ensa.stageensa.shared.files;

import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.security.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Autorisation de téléchargement recalculée à partir du dossier lié au fichier (RG6).
 * Un fichier hors périmètre est traité comme introuvable.
 */
@Component
public class DocumentAccess {

    private final JdbcTemplate jdbc;

    public DocumentAccess(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean canRead(Actor actor, long documentId) {
        if (exists("SELECT COUNT(*) FROM document WHERE id = ? AND owner_account_id = ?", documentId, actor.id())) {
            return true;
        }
        return switch (actor.role()) {
            case ETUDIANT -> studentCan(actor.id(), documentId);
            case ENTREPRISE -> companyCan(actor.id(), documentId);
            case ENSEIGNANT -> teacherCan(actor.id(), documentId);
            case COORDINATEUR -> coordinatorCan(actor.id(), documentId);
        };
    }

    private boolean studentCan(long studentId, long doc) {
        return exists("""
                SELECT COUNT(*) FROM agreement g WHERE g.student_id = ? AND ? IN (g.generated_document_id, g.signed_document_id)""",
                studentId, doc)
                || exists("""
                SELECT COUNT(*) FROM progress_report r JOIN agreement g ON g.id = r.agreement_id
                WHERE g.student_id = ? AND r.document_id = ?""", studentId, doc)
                || exists("""
                SELECT COUNT(*) FROM minutes m JOIN defense d ON d.id = m.defense_id JOIN agreement g ON g.id = d.agreement_id
                WHERE g.student_id = ? AND m.document_id = ?""", studentId, doc);
    }

    private boolean companyCan(long memberId, long doc) {
        // Le responsable voit les dossiers de l'entreprise ; un tuteur seulement ses conventions affectées.
        String scope = """
                JOIN company_member cm ON cm.company_id = g.company_id AND cm.account_id = ?
                WHERE (cm.is_manager = 1 OR g.tutor_account_id = cm.account_id)""";
        return exists("""
                SELECT COUNT(*) FROM application a JOIN offer o ON o.id = a.offer_id
                JOIN company_member cm ON cm.company_id = o.company_id AND cm.account_id = ? AND cm.is_manager = 1
                WHERE ? IN (a.cv_document_id, a.letter_document_id)""", memberId, doc)
                || exists("SELECT COUNT(*) FROM agreement g " + scope
                + " AND ? IN (g.generated_document_id, g.signed_document_id)", memberId, doc)
                || exists("SELECT COUNT(*) FROM progress_report r JOIN agreement g ON g.id = r.agreement_id " + scope
                + " AND r.document_id = ?", memberId, doc);
    }

    private boolean teacherCan(long teacherId, long doc) {
        String supervised = "EXISTS (SELECT 1 FROM supervision s WHERE s.agreement_id = g.id AND s.teacher_id = ? "
                + "AND s.ended_at IS NULL)";
        String jury = "EXISTS (SELECT 1 FROM defense d JOIN jury_member j ON j.defense_id = d.id "
                + "WHERE d.agreement_id = g.id AND j.teacher_id = ?)";
        return exists("SELECT COUNT(*) FROM agreement g WHERE " + supervised
                + " AND ? IN (g.generated_document_id, g.signed_document_id)", teacherId, doc)
                || exists("SELECT COUNT(*) FROM progress_report r JOIN agreement g ON g.id = r.agreement_id WHERE ("
                + supervised + " OR (r.kind = 'FINAL' AND " + jury + ")) AND r.document_id = ?",
                teacherId, teacherId, doc)
                || exists("""
                SELECT COUNT(*) FROM minutes m JOIN jury_member j ON j.defense_id = m.defense_id
                WHERE j.teacher_id = ? AND m.document_id = ?""", teacherId, doc);
    }

    private boolean coordinatorCan(long coordinatorId, long doc) {
        String scope = "JOIN coordinator_program cp ON cp.program_id = g.program_id AND cp.account_id = ?";
        return exists("""
                SELECT COUNT(*) FROM application a JOIN enrollment e ON e.id = a.enrollment_id
                JOIN coordinator_program cp ON cp.program_id = e.program_id AND cp.account_id = ?
                WHERE ? IN (a.cv_document_id, a.letter_document_id)""", coordinatorId, doc)
                || exists("SELECT COUNT(*) FROM agreement g " + scope
                + " WHERE ? IN (g.generated_document_id, g.signed_document_id)", coordinatorId, doc)
                || exists("SELECT COUNT(*) FROM progress_report r JOIN agreement g ON g.id = r.agreement_id " + scope
                + " WHERE r.document_id = ?", coordinatorId, doc)
                || exists("SELECT COUNT(*) FROM minutes m JOIN defense d ON d.id = m.defense_id "
                + "JOIN agreement g ON g.id = d.agreement_id " + scope + " WHERE m.document_id = ?",
                coordinatorId, doc);
    }

    private boolean exists(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n != null && n > 0;
    }

    public static boolean isRole(Actor actor, Role role) {
        return actor.role() == role;
    }
}
