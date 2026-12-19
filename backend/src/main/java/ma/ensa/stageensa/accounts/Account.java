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
import ma.ensa.stageensa.shared.security.EmailNormalizer;
import ma.ensa.stageensa.shared.security.Role;

/** Compte d'authentification : une adresse, un rôle, un hachage BCrypt (RG1, RG2). */
@Entity
@Table(name = "account")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "email_normalized", nullable = false)
    private String emailNormalized;

    // Après l'insertion, seul PasswordService remplace ce champ et incrémente la version.
    @Column(name = "password_hash", nullable = false, updatable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    protected Account() {
    }

    public Account(String email, String passwordHash, Role role, String fullName, Instant createdAt) {
        this.email = email.trim();
        this.emailNormalized = EmailNormalizer.normalize(email);
        this.passwordHash = passwordHash;
        this.role = role;
        this.fullName = fullName.trim();
        this.active = true;
        this.createdAt = createdAt;
    }

    public void deactivate(Instant at) {
        this.active = false;
        this.deactivatedAt = at;
    }

    public void activate() {
        this.active = true;
        this.deactivatedAt = null;
    }

    public void rename(String fullName) {
        this.fullName = fullName.trim();
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getEmailNormalized() { return emailNormalized; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public String getFullName() { return fullName; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDeactivatedAt() { return deactivatedAt; }
}
