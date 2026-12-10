package ma.ensa.stageensa.agreements;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import ma.ensa.stageensa.shared.error.BusinessException;

/** Avenant numéroté d'une convention signée (RG29). */
@Entity
@Table(name = "agreement_amendment")
public class AgreementAmendment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agreement_id", nullable = false)
    private Long agreementId;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(nullable = false)
    private String reason;

    @Column(name = "new_end_date")
    private LocalDate newEndDate;

    @Column(name = "new_subject")
    private String newSubject;

    @Column(name = "new_missions", columnDefinition = "text")
    private String newMissions;

    @Column(name = "new_tutor_id")
    private Long newTutorId;

    @Column(name = "new_stipend")
    private BigDecimal newStipend;

    @Column(nullable = false)
    private String status;

    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_reason")
    private String decisionReason;

    protected AgreementAmendment() {
    }

    public AgreementAmendment(Long agreementId, int versionNo, String reason, LocalDate newEndDate, String newSubject,
                              String newMissions, Long newTutorId, BigDecimal newStipend, Long requestedBy,
                              Instant requestedAt) {
        this.agreementId = agreementId;
        this.versionNo = versionNo;
        this.reason = reason;
        this.newEndDate = newEndDate;
        this.newSubject = newSubject;
        this.newMissions = newMissions;
        this.newTutorId = newTutorId;
        this.newStipend = newStipend;
        this.status = "DEMANDE";
        this.requestedBy = requestedBy;
        this.requestedAt = requestedAt;
    }

    public void decide(boolean approve, String reason, long coordinatorId, Instant at) {
        if (!"DEMANDE".equals(status)) {
            throw BusinessException.conflict("INVALID_TRANSITION", "Cet avenant a déjà fait l'objet d'une décision.");
        }
        if (!approve && (reason == null || reason.isBlank())) {
            throw BusinessException.invalidField("reason", "Le motif du refus est obligatoire.");
        }
        this.status = approve ? "APPROUVE" : "REFUSE";
        this.decisionReason = reason == null || reason.isBlank() ? null : reason.trim();
        this.decidedBy = coordinatorId;
        this.decidedAt = at;
    }

    public Long getId() { return id; }
    public Long getAgreementId() { return agreementId; }
    public int getVersionNo() { return versionNo; }
    public String getReason() { return reason; }
    public LocalDate getNewEndDate() { return newEndDate; }
    public String getNewSubject() { return newSubject; }
    public String getNewMissions() { return newMissions; }
    public Long getNewTutorId() { return newTutorId; }
    public BigDecimal getNewStipend() { return newStipend; }
    public String getStatus() { return status; }
}
