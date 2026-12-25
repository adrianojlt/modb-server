package pt.adrianojlt.modb.sync.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = UserSync.TABLE_NAME)
public class UserSync {

    public static final String TABLE_NAME = "user_sync";

    @EmbeddedId
    private UserSyncId id;

    @Column(name = "payload", nullable = false, columnDefinition = "LONGTEXT")
    private String payload;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserSync() {
    }

    public UserSync(UserSyncId id, String payload, Instant updatedAt) {
        this.id = id;
        this.payload = payload;
        this.updatedAt = updatedAt;
    }

    public UserSyncId getId() {
        return id;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updatePayload(String payload, Instant updatedAt) {
        this.payload = payload;
        this.updatedAt = updatedAt;
    }
}
