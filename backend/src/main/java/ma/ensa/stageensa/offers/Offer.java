package ma.ensa.stageensa.offers;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import ma.ensa.stageensa.shared.error.BusinessException;

/** Offre de stage : transitions locales du cycle RG9 encapsulées dans l'entité. */
@Entity
@Table(name = "offer")
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "year_id", nullable = false)
    private Long yearId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "additional_info", columnDefinition = "text")
    private String additionalInfo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferType type;

    @Column(name = "duration_months", nullable = false)
    private int durationMonths;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(nullable = false)
    private LocalDate deadline;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private String location;

    @Column(nullable = false)
    private int places;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferStatus status;

    @Column(name = "review_round", nullable = false)
    private int reviewRound;

    @Column(name = "refusal_reason")
    private String refusalReason;

    @Column(name = "closed_reason")
    private String closedReason;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "offer_program", joinColumns = @JoinColumn(name = "offer_id"))
    @Column(name = "program_id")
    private Set<Long> programIds = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "offer_skill", joinColumns = @JoinColumn(name = "offer_id"))
    @Column(name = "skill")
    private Set<String> skills = new LinkedHashSet<>();

    protected Offer() {
    }

    public Offer(Long companyId, Long yearId, Long createdBy, Instant createdAt) {
        this.companyId = companyId;
        this.yearId = yearId;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.status = OfferStatus.BROUILLON;
    }

    /** Édition complète, possible en brouillon ou après refus (retour au brouillon, RG9). */
    public void editAll(String title, String description, String additionalInfo, OfferType type, int durationMonths,
                        LocalDate startDate, LocalDate deadline, String city, String location, int places,
                        Set<Long> programIds, Set<String> skills) {
        if (status != OfferStatus.BROUILLON && status != OfferStatus.REFUSEE) {
            throw BusinessException.conflict("OFFER_NOT_EDITABLE",
                    "Seule une offre en brouillon ou refusée peut être modifiée entièrement.");
        }
        this.title = title.trim();
        this.description = description.trim();
        this.additionalInfo = additionalInfo == null || additionalInfo.isBlank() ? null : additionalInfo.trim();
        this.type = type;
        this.durationMonths = durationMonths;
        this.startDate = startDate;
        this.endDate = startDate.plusMonths(durationMonths).minusDays(1);
        this.deadline = deadline;
        this.city = city.trim();
        this.location = location.trim();
        this.places = places;
        this.programIds.clear();
        this.programIds.addAll(programIds);
        this.skills.clear();
        this.skills.addAll(skills);
        if (status == OfferStatus.REFUSEE) {
            this.status = OfferStatus.BROUILLON;
        }
    }

    /** RG12 : après publication, seules la description complémentaire et la date limite évoluent. */
    public void editPublished(String additionalInfo, LocalDate deadline) {
        if (status != OfferStatus.PUBLIEE) {
            throw BusinessException.conflict("OFFER_NOT_EDITABLE", "Cette offre n'est pas publiée.");
        }
        this.additionalInfo = additionalInfo == null || additionalInfo.isBlank() ? null : additionalInfo.trim();
        this.deadline = deadline;
    }

    public void submit(Instant at) {
        if (status != OfferStatus.BROUILLON) {
            throw BusinessException.conflict("INVALID_TRANSITION", "Seule une offre en brouillon peut être soumise.");
        }
        this.status = OfferStatus.EN_ATTENTE;
        this.reviewRound++;
        this.refusalReason = null;
        this.submittedAt = at;
    }

    public void refuse(String reason) {
        requireStatus(OfferStatus.EN_ATTENTE);
        this.status = OfferStatus.REFUSEE;
        this.refusalReason = reason.trim();
    }

    public void publish(Instant at) {
        requireStatus(OfferStatus.EN_ATTENTE);
        this.status = OfferStatus.PUBLIEE;
        this.publishedAt = at;
    }

    public void close(String reason, Instant at) {
        requireStatus(OfferStatus.PUBLIEE);
        this.status = OfferStatus.CLOTUREE;
        this.closedReason = reason;
        this.closedAt = at;
    }

    private void requireStatus(OfferStatus expected) {
        if (status != expected) {
            throw BusinessException.conflict("INVALID_TRANSITION",
                    "Transition impossible depuis l'état " + status + ".");
        }
    }

    public Long getId() { return id; }
    public Long getCompanyId() { return companyId; }
    public Long getYearId() { return yearId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getAdditionalInfo() { return additionalInfo; }
    public OfferType getType() { return type; }
    public int getDurationMonths() { return durationMonths; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalDate getDeadline() { return deadline; }
    public String getCity() { return city; }
    public String getLocation() { return location; }
    public int getPlaces() { return places; }
    public OfferStatus getStatus() { return status; }
    public int getReviewRound() { return reviewRound; }
    public String getRefusalReason() { return refusalReason; }
    public String getClosedReason() { return closedReason; }
    public Instant getPublishedAt() { return publishedAt; }
    public Set<Long> getProgramIds() { return programIds; }
    public Set<String> getSkills() { return skills; }
}
