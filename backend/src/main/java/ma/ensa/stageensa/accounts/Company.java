package ma.ensa.stageensa.accounts;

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

/** Entreprise d'accueil représentée par un responsable et des tuteurs. */
@Entity
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String sector;

    @Column(nullable = false)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status", nullable = false)
    private CompanyStatus validationStatus;

    @Column(name = "decision_reason")
    private String decisionReason;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Company() {
    }

    public Company(String name, String sector, String city, Instant createdAt) {
        this.name = name.trim();
        this.sector = sector.trim();
        this.city = city.trim();
        this.validationStatus = CompanyStatus.EN_ATTENTE;
        this.createdAt = createdAt;
    }

    /** Décision de la coordination ; un refus exige un motif (RG45). */
    public void decide(boolean approve, String reason, long coordinatorId, Instant at) {
        if (!approve && (reason == null || reason.isBlank())) {
            throw BusinessException.invalidField("reason", "Le motif du refus est obligatoire.");
        }
        if (validationStatus == CompanyStatus.VALIDEE && approve) {
            throw BusinessException.conflict("COMPANY_ALREADY_VALIDATED", "Cette entreprise est déjà validée.");
        }
        this.validationStatus = approve ? CompanyStatus.VALIDEE : CompanyStatus.REFUSEE;
        this.decisionReason = approve ? null : reason.trim();
        this.decidedAt = at;
        this.decidedBy = coordinatorId;
    }

    public boolean isValidated() {
        return validationStatus == CompanyStatus.VALIDEE;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getSector() { return sector; }
    public String getCity() { return city; }
    public CompanyStatus getValidationStatus() { return validationStatus; }
    public String getDecisionReason() { return decisionReason; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
