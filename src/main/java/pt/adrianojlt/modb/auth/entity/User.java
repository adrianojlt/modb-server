package pt.adrianojlt.modb.auth.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = User.TABLE_NAME)
public class User {

    public static final String TABLE_NAME = "users";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "google_sub", unique = true, length = 255)
    private String googleSub;

    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Column(name = "display_name", length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private UserRole role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    protected User() {
    }

    public User(
            String email,
            String googleSub,
            String passwordHash,
            String displayName,
            UserRole role,
            Instant createdAt) {
        this.role = role;
        this.email = email;
        this.googleSub = googleSub;
        this.createdAt = createdAt;
        this.lastSeenAt = createdAt;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public UserRole getRole() {
        return role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void markSeen(Instant seenAt) {
        this.lastSeenAt = seenAt;
    }

    public void approve() {
        this.role = UserRole.USER;
    }

    public void promoteToAdmin() {
        this.role = UserRole.ADMIN;
    }

    public void clearPasswordHash() {
        this.passwordHash = null;
    }

    public void linkGoogleSub(String subject) {
        this.googleSub = subject;
    }

    public void updateDisplayNameIfBlank(String candidate) {
        if ((this.displayName == null || this.displayName.isBlank()) && candidate != null && !candidate.isBlank()) {
            this.displayName = candidate.trim();
        }
    }
}
