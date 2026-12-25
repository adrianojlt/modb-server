package pt.adrianojlt.modb.sync.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class UserSyncId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "section", nullable = false, length = 64)
    private String section;

    protected UserSyncId() {
    }

    public UserSyncId(Long userId, String section) {
        this.userId = userId;
        this.section = section;
    }

    public Long getUserId() {
        return userId;
    }

    public String getSection() {
        return section;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }

        if (!(other instanceof UserSyncId that)) {
            return false;
        }

        return Objects.equals(userId, that.userId) && Objects.equals(section, that.section);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, section);
    }
}
