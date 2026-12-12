package ma.ensa.stageensa.applications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import ma.ensa.stageensa.shared.error.BusinessException;

/** Candidature : année et type figés depuis l'offre (FK composite) pour l'unicité RG23. */
@Entity
@Table(name = "application")
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "enrollment_id", nullable = false)
    private Long enrollmentId;

    @Column(name = "offer_id", nullable = false)
    private Long offerId;

    @Column(name = "year_id", nullable = false)
    private Long yearId;

    @Column(name = "offer_type", nullable = false)
    private String offerType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus status;

    private String message;

    @Column(name = "cv_document_id", nullable = false)
    private Long cvDocumentId;

    @Column(name = "letter_document_id", nullable = false)
    private Long letterDocumentId;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected Application() {
    }

    public Application(Long studentId, Long enrollmentId, Long offerId, Long yearId, String offerType, String message,
                       Long cvDocumentId, Long letterDocumentId, Instant at) {
        this.studentId = studentId;
        this.enrollmentId = enrollmentId;
        this.offerId = offerId;
        this.yearId = yearId;
        this.offerType = offerType;
        this.message = message == null || message.isBlank() ? null : message.trim();
        this.cvDocumentId = cvDocumentId;
        this.letterDocumentId = letterDocumentId;
        this.status = ApplicationStatus.SOUMISE;
        this.submittedAt = at;
        this.updatedAt = at;
    }

    private void moveTo(ApplicationStatus next, Instant at) {
        if (!status.canMoveTo(next)) {
            throw BusinessException.conflict("INVALID_TRANSITION",
                    "Transition interdite : " + status + " → " + next + ".");
        }
        this.status = next;
        this.updatedAt = at;
    }

    public void startReview(Instant at) {
        moveTo(ApplicationStatus.EN_EXAMEN, at);
    }

    public void interview(Instant at) {
        moveTo(ApplicationStatus.ENTRETIEN, at);
    }

    public void accept(Instant at, Instant expiresAt) {
        moveTo(ApplicationStatus.ACCEPTEE, at);
        this.acceptedAt = at;
        this.expiresAt = expiresAt;
    }

    /** RG19 : le refus exige un motif visible de l'étudiant. */
    public void reject(String reason, Instant at) {
        if (reason == null || reason.isBlank()) {
            throw BusinessException.invalidField("reason", "Le motif du refus est obligatoire.");
        }
        moveTo(ApplicationStatus.REFUSEE, at);
        this.rejectionReason = reason.trim();
    }

    public void withdraw(Instant at) {
        moveTo(ApplicationStatus.RETIREE, at);
    }

    /**
     * RG22 : définition unique de l'échéance, partagée par la confirmation, la tâche d'expiration, les listes
     * et le tableau de bord. Une acceptation est échue à l'instant exact de son échéance.
     */
    public static boolean expired(String status, Instant expiresAt, Instant now) {
        return "ACCEPTEE".equals(status) && expiresAt != null && !expiresAt.isAfter(now);
    }

    /** Statut à présenter : une acceptation échue est expirée même avant le passage de la tâche planifiée. */
    public static String effectiveStatus(String status, Instant expiresAt, Instant now) {
        return expired(status, expiresAt, now) ? ApplicationStatus.EXPIREE.name() : status;
    }

    public boolean isExpiredAt(Instant now) {
        return expired(status.name(), expiresAt, now);
    }

    public void confirm(Instant at) {
        if (isExpiredAt(at)) {
            throw BusinessException.conflict("ACCEPTANCE_EXPIRED",
                    "Le délai de confirmation de cette acceptation est dépassé.");
        }
        moveTo(ApplicationStatus.CONFIRMEE, at);
        this.confirmedAt = at;
    }

    public void cancel(Instant at) {
        moveTo(ApplicationStatus.ANNULEE, at);
    }

    public void expire(Instant at) {
        moveTo(ApplicationStatus.EXPIREE, at);
    }

    public Long getId() { return id; }
    public Long getStudentId() { return studentId; }
    public Long getEnrollmentId() { return enrollmentId; }
    public Long getOfferId() { return offerId; }
    public Long getYearId() { return yearId; }
    public String getOfferType() { return offerType; }
    public ApplicationStatus getStatus() { return status; }
    public String getMessage() { return message; }
    public Long getCvDocumentId() { return cvDocumentId; }
    public Long getLetterDocumentId() { return letterDocumentId; }
    public String getRejectionReason() { return rejectionReason; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
}
