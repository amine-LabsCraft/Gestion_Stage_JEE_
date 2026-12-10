package ma.ensa.stageensa.agreements;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import ma.ensa.stageensa.shared.error.BusinessException;

/** Convention de stage : une par candidature confirmée (RG24), figée après signature (RG29). */
@Entity
@Table(name = "agreement")
public class Agreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id", nullable = false)
    private Long applicationId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "year_id", nullable = false)
    private Long yearId;

    @Column(name = "program_id", nullable = false)
    private Long programId;

    @Column(name = "offer_type", nullable = false)
    private String offerType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgreementStatus status;

    private String reference;

    @Column(name = "tutor_account_id")
    private Long tutorAccountId;

    private String subject;

    @Column(columnDefinition = "text")
    private String missions;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "has_stipend", nullable = false)
    private boolean hasStipend;

    @Column(name = "monthly_stipend")
    private BigDecimal monthlyStipend;

    @Column(name = "submission_round", nullable = false)
    private int submissionRound;

    @Column(name = "refusal_reason")
    private String refusalReason;

    @Column(name = "cancel_reason")
    private String cancelReason;

    @Column(name = "snapshot_json", columnDefinition = "text")
    private String snapshotJson;

    @Column(name = "generated_document_id")
    private Long generatedDocumentId;

    @Column(name = "signed_document_id")
    private Long signedDocumentId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "validated_at")
    private Instant validatedAt;

    @Column(name = "validated_by")
    private Long validatedBy;

    @Column(name = "signed_at")
    private Instant signedAt;

    protected Agreement() {
    }

    /** F4.1 : création automatique en brouillon à partir de la candidature confirmée. */
    public Agreement(Long applicationId, Long studentId, Long companyId, Long yearId, Long programId, String offerType,
                     LocalDate startDate, LocalDate endDate, String subject, Instant at) {
        this.applicationId = applicationId;
        this.studentId = studentId;
        this.companyId = companyId;
        this.yearId = yearId;
        this.programId = programId;
        this.offerType = offerType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.subject = subject;
        this.status = AgreementStatus.BROUILLON;
        this.createdAt = at;
        this.updatedAt = at;
    }

    /** F4.2, RG25 : complément par l'entreprise ; une convention refusée reprend en brouillon (nouveau tour). */
    public boolean complete(Long tutorAccountId, String subject, String missions, boolean hasStipend,
                            BigDecimal monthlyStipend, Instant at) {
        if (status != AgreementStatus.BROUILLON && status != AgreementStatus.REFUSEE) {
            throw BusinessException.conflict("AGREEMENT_NOT_EDITABLE",
                    status == AgreementStatus.SIGNEE ? "Convention signée : toute modification passe par un avenant."
                            : "La convention n'est plus modifiable dans l'état " + status + ".");
        }
        if (hasStipend && (monthlyStipend == null || monthlyStipend.signum() <= 0)) {
            throw BusinessException.invalidField("monthlyStipend",
                    "Le montant mensuel de la gratification est obligatoire et strictement positif.");
        }
        boolean reopened = status == AgreementStatus.REFUSEE;
        this.tutorAccountId = tutorAccountId;
        this.subject = subject;
        this.missions = missions;
        this.hasStipend = hasStipend;
        this.monthlyStipend = hasStipend ? monthlyStipend : null;
        this.status = AgreementStatus.BROUILLON;
        this.updatedAt = at;
        return reopened;
    }

    public void submit(Instant at) {
        require(AgreementStatus.BROUILLON);
        if (tutorAccountId == null || isBlank(subject) || isBlank(missions)) {
            throw BusinessException.conflict("AGREEMENT_INCOMPLETE",
                    "Renseignez le tuteur, le sujet et les missions avant de soumettre la convention.");
        }
        this.status = AgreementStatus.A_VALIDER;
        this.submissionRound++;
        this.refusalReason = null;
        this.submittedAt = at;
        this.updatedAt = at;
    }

    public void validate(String reference, String snapshotJson, Long documentId, long coordinatorId, Instant at) {
        require(AgreementStatus.A_VALIDER);
        this.status = AgreementStatus.VALIDEE;
        this.reference = reference;
        this.snapshotJson = snapshotJson;
        this.generatedDocumentId = documentId;
        this.validatedBy = coordinatorId;
        this.validatedAt = at;
        this.updatedAt = at;
    }

    public void refuse(String reason, Instant at) {
        require(AgreementStatus.A_VALIDER);
        if (isBlank(reason)) {
            throw BusinessException.invalidField("reason", "Le motif du refus est obligatoire.");
        }
        this.status = AgreementStatus.REFUSEE;
        this.refusalReason = reason.trim();
        this.updatedAt = at;
    }

    public void sign(Long signedDocumentId, Instant at) {
        require(AgreementStatus.VALIDEE);
        this.status = AgreementStatus.SIGNEE;
        this.signedDocumentId = signedDocumentId;
        this.signedAt = at;
        this.updatedAt = at;
    }

    public void cancel(String reason, Instant at) {
        if (status == AgreementStatus.SIGNEE || status == AgreementStatus.ANNULEE) {
            throw BusinessException.conflict("INVALID_TRANSITION",
                    "Une convention " + status + " ne peut pas être annulée.");
        }
        if (isBlank(reason)) {
            throw BusinessException.invalidField("reason", "Le motif de l'annulation est obligatoire.");
        }
        this.status = AgreementStatus.ANNULEE;
        this.cancelReason = reason.trim();
        this.updatedAt = at;
    }

    /** RG29 : application d'un avenant approuvé ; l'instantané et le PDF validés restent inchangés. */
    public void applyAmendment(LocalDate newEnd, String newSubject, String newMissions, Long newTutor,
                               BigDecimal newStipend, Instant at) {
        require(AgreementStatus.SIGNEE);
        if (newEnd != null) {
            this.endDate = newEnd;
        }
        if (!isBlank(newSubject)) {
            this.subject = newSubject;
        }
        if (!isBlank(newMissions)) {
            this.missions = newMissions;
        }
        if (newTutor != null) {
            this.tutorAccountId = newTutor;
        }
        if (newStipend != null) {
            this.hasStipend = true;
            this.monthlyStipend = newStipend;
        }
        this.updatedAt = at;
    }

    private void require(AgreementStatus expected) {
        if (status != expected) {
            throw BusinessException.conflict("INVALID_TRANSITION",
                    "Transition impossible : la convention est " + status + ".");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public Long getId() { return id; }
    public Long getApplicationId() { return applicationId; }
    public Long getStudentId() { return studentId; }
    public Long getCompanyId() { return companyId; }
    public Long getYearId() { return yearId; }
    public Long getProgramId() { return programId; }
    public String getOfferType() { return offerType; }
    public AgreementStatus getStatus() { return status; }
    public String getReference() { return reference; }
    public Long getTutorAccountId() { return tutorAccountId; }
    public String getSubject() { return subject; }
    public String getMissions() { return missions; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public boolean isHasStipend() { return hasStipend; }
    public BigDecimal getMonthlyStipend() { return monthlyStipend; }
    public int getSubmissionRound() { return submissionRound; }
    public String getRefusalReason() { return refusalReason; }
    public String getCancelReason() { return cancelReason; }
    public String getSnapshotJson() { return snapshotJson; }
    public Long getGeneratedDocumentId() { return generatedDocumentId; }
    public Long getSignedDocumentId() { return signedDocumentId; }
    public Instant getValidatedAt() { return validatedAt; }
    public Instant getSignedAt() { return signedAt; }
}
