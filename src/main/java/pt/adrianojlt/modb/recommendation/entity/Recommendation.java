package pt.adrianojlt.modb.recommendation.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.recommendation.dto.RecommendationRequest;

@Entity
@Table(name = Recommendation.TABLE_NAME)
public class Recommendation {

    public static final String TABLE_NAME = "recommendations";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recommended_by")
    private User recommendedBy;

    @Column(name = "title_id", nullable = false, length = 12)
    private String titleId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "title_year", nullable = false, length = 20)
    private String year;

    @Column(name = "title_type", nullable = false, length = 16)
    private String type;

    @Column(name = "poster", length = 500)
    private String poster;

    @Column(name = "message", length = 200)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 16)
    private WatchStatus previousStatus;

    @Column(name = "recommended_at", nullable = false)
    private Instant recommendedAt;

    @Column(name = "dismissed_at")
    private Instant dismissedAt;

    protected Recommendation() {
    }

    public Recommendation(User user, String titleId) {
        this.user = user;
        this.titleId = titleId;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public User getRecommendedBy() {
        return recommendedBy;
    }

    public String getTitleId() {
        return titleId;
    }

    public String getTitle() {
        return title;
    }

    public String getYear() {
        return year;
    }

    public String getType() {
        return type;
    }

    public String getPoster() {
        return poster;
    }

    public String getMessage() {
        return message;
    }

    public WatchStatus getPreviousStatus() {
        return previousStatus;
    }

    public Instant getRecommendedAt() {
        return recommendedAt;
    }

    public Instant getDismissedAt() {
        return dismissedAt;
    }

    /** Makes it active with the data of the request, also when it was already sent or dismissed before. */
    public void send(
            RecommendationRequest request,
            User sender,
            WatchStatus currentStatus,
            Instant sentAt) {
        this.year = request.year();
        this.type = request.type();
        this.title = request.title();
        this.poster = request.poster();
        this.message = request.message();
        this.dismissedAt = null;
        this.recommendedBy = sender;
        this.recommendedAt = sentAt;
        this.previousStatus = currentStatus;
    }
}
