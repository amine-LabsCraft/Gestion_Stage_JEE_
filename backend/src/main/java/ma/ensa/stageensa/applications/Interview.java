package ma.ensa.stageensa.applications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Entretien d'une candidature (F3.4) : lieu ou lien de visioconférence. */
@Entity
@Table(name = "interview")
public class Interview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id", nullable = false)
    private Long applicationId;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    private String location;

    @Column(name = "video_link")
    private String videoLink;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Interview() {
    }

    public Interview(Long applicationId, Instant createdAt) {
        this.applicationId = applicationId;
        this.createdAt = createdAt;
    }

    public void schedule(Instant at, String location, String videoLink, Instant now) {
        this.scheduledAt = at;
        this.location = location;
        this.videoLink = videoLink;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public Long getApplicationId() { return applicationId; }
    public Instant getScheduledAt() { return scheduledAt; }
    public String getLocation() { return location; }
    public String getVideoLink() { return videoLink; }
}
