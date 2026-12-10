package ma.ensa.stageensa.internships;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Affectation d'un encadrant pédagogique ; une seule courante par convention, historique conservé. */
@Entity
@Table(name = "supervision")
public class Supervision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agreement_id", nullable = false)
    private Long agreementId;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "year_id", nullable = false)
    private Long yearId;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "assigned_by", nullable = false)
    private Long assignedBy;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected Supervision() {
    }

    public Supervision(Long agreementId, Long teacherId, Long yearId, Long assignedBy, Instant assignedAt) {
        this.agreementId = agreementId;
        this.teacherId = teacherId;
        this.yearId = yearId;
        this.assignedBy = assignedBy;
        this.assignedAt = assignedAt;
    }

    public void end(Instant at) {
        this.endedAt = at;
    }

    public Long getId() { return id; }
    public Long getAgreementId() { return agreementId; }
    public Long getTeacherId() { return teacherId; }
    public Long getYearId() { return yearId; }
    public Instant getEndedAt() { return endedAt; }
}
